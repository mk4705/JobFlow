package com.jobflow.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobflow.exception.BadRequestException;
import com.jobflow.model.JobType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Validates and normalizes job-type specific payloads into clean JSON.
 */
@Component
public class JobPayloadValidator {

    private static final Set<String> REPORT_TYPES =
            Set.of("ALL_SHIPMENTS", "STATUS_SUMMARY", "DELAYED_AND_EXCEPTIONS");

    private final EmailPolicyValidator emailPolicyValidator;
    private final UrlSafetyValidator urlSafetyValidator;
    private final ObjectMapper objectMapper;

    public JobPayloadValidator(
            EmailPolicyValidator emailPolicyValidator,
            UrlSafetyValidator urlSafetyValidator,
            ObjectMapper objectMapper) {
        this.emailPolicyValidator = emailPolicyValidator;
        this.urlSafetyValidator = urlSafetyValidator;
        this.objectMapper = objectMapper;
    }

    public String validateAndSerialize(JobType jobType, Map<String, Object> rawPayload) {
        if (rawPayload == null) {
            throw new BadRequestException("Job payload is required");
        }

        Map<String, Object> normalized = new LinkedHashMap<>();
        switch (jobType) {
            case SEND_EMAIL -> {
                String recipient = emailPolicyValidator.validateRecipient(asString(rawPayload.get("recipientEmail")));
                String subject = requireNonBlank(rawPayload.get("subject"), "subject", 200);
                String message = requireNonBlank(rawPayload.get("message"), "message", 5000);
                normalized.put("recipientEmail", recipient);
                normalized.put("subject", subject);
                normalized.put("message", message);
            }
            case GENERATE_REPORT -> {
                String reportType = asString(rawPayload.get("reportType"));
                if (reportType == null || reportType.isBlank()) {
                    reportType = "ALL_SHIPMENTS";
                }
                reportType = reportType.trim().toUpperCase();
                if (!REPORT_TYPES.contains(reportType)) {
                    throw new BadRequestException("Unsupported reportType: " + reportType);
                }
                String startDate = normalizeOptionalDate(rawPayload.get("startDate"), "startDate");
                String endDate = normalizeOptionalDate(rawPayload.get("endDate"), "endDate");
                if (startDate != null && endDate != null && LocalDate.parse(startDate).isAfter(LocalDate.parse(endDate))) {
                    throw new BadRequestException("startDate cannot be after endDate");
                }
                normalized.put("reportType", reportType);
                if (startDate != null) {
                    normalized.put("startDate", startDate);
                }
                if (endDate != null) {
                    normalized.put("endDate", endDate);
                }
            }
            case HEALTH_CHECK -> {
                String targetUrl = asString(rawPayload.get("targetUrl"));
                urlSafetyValidator.validateSyntaxAndAllowlist(targetUrl);
                normalized.put("targetUrl", targetUrl.trim());
            }
        }

        try {
            return objectMapper.writeValueAsString(normalized);
        } catch (JsonProcessingException ex) {
            throw new BadRequestException("Unable to serialize job payload");
        }
    }

    public Map<String, Object> parsePayload(String payloadJson) {
        try {
            return objectMapper.readValue(payloadJson, new TypeReference<>() {});
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String requireNonBlank(Object value, String fieldName, int maxLen) {
        String text = asString(value);
        if (text == null || text.isBlank()) {
            throw new BadRequestException(fieldName + " is required");
        }
        String trimmed = text.trim();
        if (trimmed.length() > maxLen) {
            throw new BadRequestException(fieldName + " must be " + maxLen + " characters or less");
        }
        return trimmed;
    }

    private String normalizeOptionalDate(Object value, String fieldName) {
        String text = asString(value);
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim()).toString();
        } catch (DateTimeParseException ex) {
            throw new BadRequestException(fieldName + " must be in YYYY-MM-DD format");
        }
    }
}
