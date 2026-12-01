package com.jobflow.repository;

import com.jobflow.model.Shipment;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {
    List<Shipment> findAllByOrderByShippedAtDesc();

    List<Shipment> findByShippedAtBetweenOrderByShippedAtDesc(Instant start, Instant end);
}
