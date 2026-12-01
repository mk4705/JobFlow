package com.jobflow.controller;

import com.jobflow.dto.ArtifactDto;
import com.jobflow.dto.ArtifactPreviewDto;
import com.jobflow.exception.ResourceNotFoundException;
import com.jobflow.model.JobArtifact;
import com.jobflow.repository.JobExecutionRepository;
import com.jobflow.service.ArtifactService;
import com.jobflow.service.JobMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for listing, previewing, and downloading generated CSV report artifacts.
 */
@RestController
@RequestMapping("/api/artifacts")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ArtifactController {

    private static final MediaType TEXT_CSV_UTF8 = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final ArtifactService artifactService;
    private final JobExecutionRepository executionRepository;
    private final JobMapper jobMapper;

    public ArtifactController(
            ArtifactService artifactService,
            JobExecutionRepository executionRepository,
            JobMapper jobMapper) {
        this.artifactService = artifactService;
        this.executionRepository = executionRepository;
        this.jobMapper = jobMapper;
    }

    @GetMapping
    public List<ArtifactDto> listByExecution(@RequestParam Long executionId) {
        if (!executionRepository.existsById(executionId)) {
            throw new ResourceNotFoundException("Execution not found: " + executionId);
        }
        return artifactService.listForExecution(executionId);
    }

    @GetMapping("/{id}")
    public ArtifactDto getArtifact(@PathVariable Long id) {
        JobArtifact artifact = artifactService.getArtifactOrThrow(id);
        return jobMapper.toArtifactDto(artifact);
    }

    @GetMapping("/{id}/preview")
    public ArtifactPreviewDto previewArtifact(@PathVariable Long id) {
        JobArtifact artifact = artifactService.getArtifactOrThrow(id);
        ArtifactDto metadata = jobMapper.toArtifactDto(artifact);
        return new ArtifactPreviewDto(
                metadata.id(),
                metadata.executionId(),
                metadata.jobId(),
                metadata.fileName(),
                metadata.contentType(),
                metadata.fileSizeBytes(),
                metadata.summary(),
                metadata.createdAt(),
                artifact.getCsvContent());
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadArtifact(@PathVariable Long id) {
        JobArtifact artifact = artifactService.getArtifactOrThrow(id);
        byte[] bytes = artifact.getCsvContent().getBytes(StandardCharsets.UTF_8);
        String safeFileName = sanitizeFileName(artifact.getFileName());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(TEXT_CSV_UTF8);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(safeFileName, StandardCharsets.UTF_8).build());
        headers.setContentLength(bytes.length);

        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    private String sanitizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "report.csv";
        }
        return fileName.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
