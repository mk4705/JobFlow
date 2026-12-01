package com.jobflow.handler;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.model.Job;
import com.jobflow.model.JobType;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.retry.NonRetryableJobException;
import com.jobflow.retry.RetryableJobException;
import com.jobflow.service.EmailPolicyValidator;
import com.jobflow.service.JobPayloadValidator;
import com.jobflow.worker.ClaimedExecution;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.Map;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Executes {@code SEND_EMAIL} jobs via Spring Boot {@link JavaMailSender}.
 *
 * <p>Enforces recipient allowlist, hourly sending limits, and conservative SMTP failure
 * classification so ambiguous post-DATA timeouts are not blindly auto-retried.
 */
@Component
public class SendEmailJobHandler implements JobHandler {

    private final JavaMailSender mailSender;
    private final EmailPolicyValidator emailPolicyValidator;
    private final JobPayloadValidator payloadValidator;
    private final JobExecutionRepository executionRepository;
    private final JobFlowProperties properties;

    public SendEmailJobHandler(
            JavaMailSender mailSender,
            EmailPolicyValidator emailPolicyValidator,
            JobPayloadValidator payloadValidator,
            JobExecutionRepository executionRepository,
            JobFlowProperties properties) {
        this.mailSender = mailSender;
        this.emailPolicyValidator = emailPolicyValidator;
        this.payloadValidator = payloadValidator;
        this.executionRepository = executionRepository;
        this.properties = properties;
    }

    @Override
    public JobType supportedType() {
        return JobType.SEND_EMAIL;
    }

    @Override
    public JobExecutionResult execute(Job job, ClaimedExecution claimedExecution) {
        Map<String, Object> payload = payloadValidator.parsePayload(job.getPayloadJson());
        String recipient = emailPolicyValidator.validateRecipient(asString(payload.get("recipientEmail")));
        String subject = asString(payload.get("subject"));
        String body = asString(payload.get("message"));

        if (subject == null || subject.isBlank() || body == null || body.isBlank()) {
            throw new NonRetryableJobException("Email subject and message must not be empty");
        }

        int maxPerHour = Math.max(1, properties.getEmail().getMaxPerHour());
        long sentLastHour = executionRepository.countSuccessfulEmailsSince(Instant.now().minusSeconds(3600));
        if (sentLastHour >= maxPerHour) {
            throw new NonRetryableJobException(
                    "Hourly email sending limit (" + maxPerHour + "/hour) reached; skipping send");
        }

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(properties.getEmail().getFrom());
        mail.setTo(recipient);
        mail.setSubject(subject);
        mail.setText(body);

        try {
            mailSender.send(mail);
            return new JobExecutionResult(
                    "Email delivered to SMTP server for recipient '" + recipient + "' with subject '" + subject + "'");
        } catch (MailAuthenticationException ex) {
            throw new NonRetryableJobException("SMTP authentication failed; check SMTP credentials", ex);
        } catch (MailParseException | MailPreparationException ex) {
            throw new NonRetryableJobException("Invalid email message payload: " + ex.getMessage(), ex);
        } catch (MailSendException ex) {
            throw classifyMailSendFailure(ex);
        } catch (MailException ex) {
            throw new NonRetryableJobException(
                    "Ambiguous mail failure (" + ex.getMessage() + "); auto-retry skipped to prevent duplicates", ex);
        }
    }

    /**
     * Only pre-send connection/DNS errors are safe to auto-retry. Post-handshake read timeouts
     * or partial SMTP failures may mean the SMTP server already queued the email.
     */
    private RuntimeException classifyMailSendFailure(MailSendException ex) {
        if (hasCause(ex, ConnectException.class) || hasCause(ex, UnknownHostException.class)) {
            return new RetryableJobException("SMTP server unreachable before send: " + ex.getMessage(), ex);
        }
        if (hasCause(ex, SocketTimeoutException.class)) {
            return new NonRetryableJobException(
                    "Ambiguous SMTP outcome (socket timeout after connection). Auto-retry disabled to avoid duplicate emails.",
                    ex);
        }
        return new NonRetryableJobException(
                "Ambiguous SMTP send outcome (" + ex.getMessage()
                        + "). Inspect SMTP server status before using manual retry.",
                ex);
    }

    private boolean hasCause(Throwable root, Class<? extends Throwable> targetType) {
        Throwable current = root;
        while (current != null) {
            if (targetType.isInstance(current)) {
                return true;
            }
            if (current instanceof MailSendException mse && mse.getFailedMessages() != null) {
                for (Exception nested : mse.getFailedMessages().values()) {
                    if (hasCause(nested, targetType)) {
                        return true;
                    }
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
