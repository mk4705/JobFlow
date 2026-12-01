package com.jobflow.repository;

import com.jobflow.model.JobArtifact;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobArtifactRepository extends JpaRepository<JobArtifact, Long> {
    List<JobArtifact> findByExecutionIdOrderByCreatedAtDesc(Long executionId);

    Optional<JobArtifact> findFirstByExecutionIdOrderByCreatedAtDesc(Long executionId);
}
