package com.jobflow.repository;

import com.jobflow.model.WorkerNode;
import com.jobflow.model.WorkerStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkerNodeRepository extends JpaRepository<WorkerNode, String> {
    List<WorkerNode> findAllByOrderByWorkerIdAsc();

    long countByStatus(WorkerStatus status);
}
