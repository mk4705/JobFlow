package com.jobflow.dto;

import java.util.List;

/**
 * Exposes non-secret email sending policy details (permitted recipients/domains and
 * hourly limit) for the authenticated UI.
 */
public record EmailPolicyDto(
        List<String> allowedAddresses,
        List<String> allowedDomains,
        int maxPerHour
) {
}
