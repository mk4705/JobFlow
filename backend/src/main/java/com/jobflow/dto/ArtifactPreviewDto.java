package com.jobflow.dto;

import java.time.Instant;
import java.util.Map;

public record ArtifactPreviewDto(
        Long id,
        Long executionId,
        Long jobId,
        String fileName,
        String contentType,
        long fileSizeBytes,
        Map<String, Object> summary,
        Instant createdAt,
        String csvContent
) {
}
