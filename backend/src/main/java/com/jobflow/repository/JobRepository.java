package com.jobflow.repository;

import com.jobflow.model.Job;
import com.jobflow.model.JobType;
import com.jobflow.model.ScheduleType;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobRepository extends JpaRepository<Job, Long> {

    @Query("""
            SELECT j FROM Job j
            WHERE j.paused = false
              AND j.scheduleType IN (:types)
              AND j.nextRunAt IS NOT NULL
              AND j.nextRunAt <= :now
            ORDER BY j.nextRunAt ASC
            """)
    List<Job> findDueRecurringJobs(
            @Param("types") List<ScheduleType> types,
            @Param("now") Instant now);

    @Query("""
            SELECT j FROM Job j
            WHERE (:searchPattern IS NULL OR LOWER(j.name) LIKE :searchPattern)
              AND (:jobType IS NULL OR j.jobType = :jobType)
              AND (:paused IS NULL OR j.paused = :paused)
            ORDER BY j.createdAt DESC, j.id DESC
            """)
    Page<Job> searchJobs(
            @Param("searchPattern") String searchPattern,
            @Param("jobType") JobType jobType,
            @Param("paused") Boolean paused,
            Pageable pageable);

    long countByPausedFalseAndScheduleTypeIn(List<ScheduleType> types);
}
