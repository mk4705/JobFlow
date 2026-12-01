package com.jobflow.service;

import com.jobflow.config.JobFlowProperties;
import com.jobflow.dto.WorkerDto;
import com.jobflow.model.WorkerNode;
import com.jobflow.model.WorkerStatus;
import com.jobflow.repository.WorkerNodeRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provides real-time worker node information from PostgreSQL, updating stale workers
 * to OFFLINE when heartbeats expire.
 */
@Service
public class WorkerService {

    private final WorkerNodeRepository workerRepository;
    private final JobFlowProperties properties;
    private final JobMapper jobMapper;

    public WorkerService(
            WorkerNodeRepository workerRepository,
            JobFlowProperties properties,
            JobMapper jobMapper) {
        this.workerRepository = workerRepository;
        this.properties = properties;
        this.jobMapper = jobMapper;
    }

    @Transactional
    public List<WorkerDto> listWorkers() {
        refreshStaleWorkers();
        return workerRepository.findAllByOrderByWorkerIdAsc().stream()
                .map(jobMapper::toWorkerDto)
                .toList();
    }

    @Transactional
    public void refreshStaleWorkers() {
        Instant cutoff = Instant.now().minusSeconds(properties.getWorker().getOfflineThresholdSeconds());
        List<WorkerNode> workers = workerRepository.findAll();
        for (WorkerNode worker : workers) {
            if (worker.getStatus() == WorkerStatus.ONLINE && worker.getLastHeartbeatAt().isBefore(cutoff)) {
                worker.setStatus(WorkerStatus.OFFLINE);
                worker.setCurrentExecutionId(null);
                workerRepository.save(worker);
            }
        }
    }
}
