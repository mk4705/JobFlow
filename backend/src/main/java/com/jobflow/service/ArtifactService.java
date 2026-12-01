package com.jobflow.service;

import com.jobflow.dto.ArtifactDto;
import com.jobflow.exception.ResourceNotFoundException;
import com.jobflow.model.JobArtifact;
import com.jobflow.repository.JobArtifactRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Retrieves generated report metadata and CSV content stored in PostgreSQL.
 */
@Service
public class ArtifactService {

    private final JobArtifactRepository artifactRepository;
    private final JobMapper jobMapper;

    public ArtifactService(JobArtifactRepository artifactRepository, JobMapper jobMapper) {
        this.artifactRepository = artifactRepository;
        this.jobMapper = jobMapper;
    }

    @Transactional(readOnly = true)
    public List<ArtifactDto> listForExecution(Long executionId) {
        return artifactRepository.findByExecutionIdOrderByCreatedAtDesc(executionId).stream()
                .map(jobMapper::toArtifactDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public JobArtifact getArtifactOrThrow(Long artifactId) {
        return artifactRepository.findById(artifactId)
                .orElseThrow(() -> new ResourceNotFoundException("Report artifact not found: " + artifactId));
    }
}
