package com.jobflow.repository;

import com.jobflow.model.ExecutionStatus;
import com.jobflow.model.JobExecution;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobExecutionRepository extends JpaRepository<JobExecution, Long> {

    @EntityGraph(attributePaths = "job")
    Optional<JobExecution> findWithJobById(Long id);

    Optional<JobExecution> findFirstByJobIdOrderByCreatedAtDescIdDesc(Long jobId);

    @EntityGraph(attributePaths = "job")
    Page<JobExecution> findByJobIdOrderByCreatedAtDescIdDesc(Long jobId, Pageable pageable);

    @EntityGraph(attributePaths = "job")
    Page<JobExecution> findByStatusOrderByCreatedAtDescIdDesc(ExecutionStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "job")
    @Query("""
            SELECT e FROM JobExecution e
            WHERE (:status IS NULL OR e.status = :status)
              AND (:jobId IS NULL OR e.job.id = :jobId)
            ORDER BY e.createdAt DESC, e.id DESC
            """)
    Page<JobExecution> searchExecutions(
            @Param("status") ExecutionStatus status,
            @Param("jobId") Long jobId,
            Pageable pageable);

    @EntityGraph(attributePaths = "job")
    List<JobExecution> findTop10ByOrderByCreatedAtDescIdDesc();

    long countByStatus(ExecutionStatus status);

    long countByStatusIn(Collection<ExecutionStatus> statuses);

    List<JobExecution> findByJobIdAndStatusIn(Long jobId, Collection<ExecutionStatus> statuses);

    @Query("""
            SELECT COUNT(e) FROM JobExecution e
            JOIN e.job j
            WHERE j.jobType = 'SEND_EMAIL'
              AND e.status = 'SUCCESS'
              AND e.finishedAt >= :since
            """)
    long countSuccessfulEmailsSince(@Param("since") Instant since);

    @Query("""
            SELECT e.status, COUNT(e) FROM JobExecution e
            GROUP BY e.status
            """)
    List<Object[]> countGroupedByStatus();
}
