package com.jobflow.service;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.dto.EmailPolicyDto;
import com.jobflow.exception.BadRequestException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Enforces recipient email format and allowlist rules configured via {@code jobflow.email.allowlist}.
 */
@Component
public class EmailPolicyValidator {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final JobFlowProperties properties;

    public EmailPolicyValidator(JobFlowProperties properties) {
        this.properties = properties;
    }

    public String validateRecipient(String recipient) {
        if (recipient == null || recipient.isBlank()) {
            throw new BadRequestException("recipientEmail is required for SEND_EMAIL jobs");
        }
        String normalized = recipient.trim().toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new BadRequestException("Invalid recipientEmail format: " + recipient);
        }

        List<String> allowlist = properties.getEmail().getAllowlistEntries().stream()
                .map(entry -> entry.toLowerCase(Locale.ROOT))
                .toList();

        if (allowlist.isEmpty()) {
            throw new BadRequestException("Email allowlist is empty; configure JOBFLOW_EMAIL_ALLOWLIST");
        }

        boolean allowed = allowlist.stream().anyMatch(entry -> {
            if (entry.startsWith("@")) {
                return normalized.endsWith(entry);
            }
            return normalized.equals(entry);
        });

        if (!allowed) {
            throw new BadRequestException(
                    "Recipient '" + normalized + "' is not permitted by email allowlist: " + allowlist);
        }
        return normalized;
    }

    public EmailPolicyDto getEmailPolicy() {
        Set<String> addresses = new LinkedHashSet<>();
        Set<String> domains = new LinkedHashSet<>();
        for (String entry : properties.getEmail().getAllowlistEntries()) {
            String normalized = entry.toLowerCase(Locale.ROOT);
            if (normalized.startsWith("@")) {
                domains.add(normalized);
            } else {
                addresses.add(normalized);
            }
        }
        return new EmailPolicyDto(
                new ArrayList<>(addresses),
                new ArrayList<>(domains),
                Math.max(1, properties.getEmail().getMaxPerHour()));
    }
}
