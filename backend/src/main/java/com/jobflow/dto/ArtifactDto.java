package com.jobflow.dto;

import java.time.Instant;
import java.util.Map;

public record ArtifactDto(
        Long id,
        Long executionId,
        Long jobId,
        String fileName,
        String contentType,
        long fileSizeBytes,
        Map<String, Object> summary,
        Instant createdAt
) {
}
