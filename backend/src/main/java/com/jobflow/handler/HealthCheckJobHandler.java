package com.jobflow.handler;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.exception.BadRequestException;
import com.jobflow.model.Job;
import com.jobflow.model.JobType;
import com.jobflow.retry.NonRetryableJobException;
import com.jobflow.retry.RetryableJobException;
import com.jobflow.service.JobPayloadValidator;
import com.jobflow.service.UrlSafetyValidator;
import com.jobflow.worker.ClaimedExecution;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Executes {@code HEALTH_CHECK} jobs by issuing an HTTP GET request to an allowlisted
 * public URL with strict SSRF protection, redirect destination validation, and timeouts.
 */
@Component
public class HealthCheckJobHandler implements JobHandler {

    private static final int MAX_REDIRECTS = 3;

    private final UrlSafetyValidator urlSafetyValidator;
    private final JobPayloadValidator payloadValidator;
    private final JobFlowProperties properties;
    private final HttpClient httpClient;

    public HealthCheckJobHandler(
            UrlSafetyValidator urlSafetyValidator,
            JobPayloadValidator payloadValidator,
            JobFlowProperties properties) {
        this.urlSafetyValidator = urlSafetyValidator;
        this.payloadValidator = payloadValidator;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofMillis(Math.max(1000, properties.getHealthCheck().getConnectTimeoutMs())))
                .build();
    }

    @Override
    public JobType supportedType() {
        return JobType.HEALTH_CHECK;
    }

    @Override
    public JobExecutionResult execute(Job job, ClaimedExecution claimedExecution) {
        Map<String, Object> payload = payloadValidator.parsePayload(job.getPayloadJson());
        String targetUrl = payload.get("targetUrl") == null ? null : String.valueOf(payload.get("targetUrl"));

        try {
            URI currentUri = urlSafetyValidator.validateForExecution(targetUrl);
            long startNanos = System.nanoTime();
            HttpResponse<Void> response = sendWithSafeRedirects(currentUri);
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000;
            Instant checkedAt = Instant.now();

            int status = response.statusCode();
            if (status >= 200 && status < 400) {
                return new JobExecutionResult(
                        "HTTP " + status + " from " + response.uri() + " in " + durationMs
                                + " ms at " + checkedAt);
            }
            if (status == 408 || status == 429 || status >= 500) {
                throw new RetryableJobException(
                        "Health check received temporary HTTP " + status + " from " + response.uri()
                                + " (" + durationMs + " ms)");
            }
            throw new NonRetryableJobException(
                    "Health check received non-retryable HTTP " + status + " from " + response.uri()
                            + " (" + durationMs + " ms)");
        } catch (BadRequestException ex) {
            throw new NonRetryableJobException("Blocked unsafe health-check target: " + ex.getMessage(), ex);
        } catch (HttpTimeoutException ex) {
            throw new RetryableJobException("HTTP health check timed out: " + ex.getMessage(), ex);
        } catch (IOException ex) {
            throw new RetryableJobException("Temporary network error during health check: " + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new RetryableJobException("Health check interrupted", ex);
        }
    }

    private HttpResponse<Void> sendWithSafeRedirects(URI initialUri) throws IOException, InterruptedException {
        URI current = initialUri;
        Duration readTimeout = Duration.ofMillis(Math.max(1000, properties.getHealthCheck().getReadTimeoutMs()));

        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpRequest request = HttpRequest.newBuilder(current)
                    .GET()
                    .timeout(readTimeout)
                    .header("User-Agent", "JobFlow-HealthCheck/1.0")
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                Optional<String> location = response.headers().firstValue("Location");
                if (location.isEmpty()) {
                    return response;
                }
                URI nextUri = current.resolve(location.get());
                // Re-validate redirect target against allowlist and private/metadata IP rules
                current = urlSafetyValidator.validateForExecution(nextUri.toString());
                continue;
            }
            return response;
        }
        throw new NonRetryableJobException("Health check exceeded maximum safe redirect limit (" + MAX_REDIRECTS + ")");
    }
}
