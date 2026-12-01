package com.jobflow.repository;

import com.jobflow.model.JobAttempt;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobAttemptRepository extends JpaRepository<JobAttempt, Long> {
    List<JobAttempt> findByExecutionIdOrderByAttemptNumberAsc(Long executionId);
}
