package com.jobflow.controller;

import com.jobflow.dto.WorkerDto;
import com.jobflow.service.WorkerService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes live worker heartbeat and claim status stored in PostgreSQL.
 */
@RestController
@RequestMapping("/api/workers")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class WorkerController {

    private final WorkerService workerService;

    public WorkerController(WorkerService workerService) {
        this.workerService = workerService;
    }

    @GetMapping
    public List<WorkerDto> listWorkers() {
        return workerService.listWorkers();
    }
}
