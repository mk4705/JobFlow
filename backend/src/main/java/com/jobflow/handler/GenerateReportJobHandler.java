package com.jobflow.handler;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobflow.model.Job;
import com.jobflow.model.JobArtifact;
import com.jobflow.model.JobType;
import com.jobflow.model.Shipment;
import com.jobflow.repository.JobArtifactRepository;
import com.jobflow.repository.ShipmentRepository;
import com.jobflow.service.JobPayloadValidator;
import com.jobflow.worker.ClaimedExecution;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Queries fictional {@link Shipment} records in PostgreSQL, builds a CSV report with
 * summary statistics, and persists the artifact in {@code job_artifacts}.
 */
@Component
public class GenerateReportJobHandler implements JobHandler {

    private final ShipmentRepository shipmentRepository;
    private final JobArtifactRepository artifactRepository;
    private final JobPayloadValidator payloadValidator;
    private final ObjectMapper objectMapper;

    public GenerateReportJobHandler(
            ShipmentRepository shipmentRepository,
            JobArtifactRepository artifactRepository,
            JobPayloadValidator payloadValidator,
            ObjectMapper objectMapper) {
        this.shipmentRepository = shipmentRepository;
        this.artifactRepository = artifactRepository;
        this.payloadValidator = payloadValidator;
        this.objectMapper = objectMapper;
    }

    @Override
    public JobType supportedType() {
        return JobType.GENERATE_REPORT;
    }

    @Override
    @Transactional
    public JobExecutionResult execute(Job job, ClaimedExecution claimedExecution) {
        Map<String, Object> payload = payloadValidator.parsePayload(job.getPayloadJson());
        String reportType = asString(payload.get("reportType"));
        if (reportType == null || reportType.isBlank()) {
            reportType = "ALL_SHIPMENTS";
        }
        String startDateStr = asString(payload.get("startDate"));
        String endDateStr = asString(payload.get("endDate"));

        List<Shipment> shipments = queryShipments(startDateStr, endDateStr);
        if ("DELAYED_AND_EXCEPTIONS".equals(reportType)) {
            shipments = shipments.stream()
                    .filter(s -> "DELAYED".equalsIgnoreCase(s.getStatus())
                            || "EXCEPTION".equalsIgnoreCase(s.getStatus()))
                    .toList();
        }

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        BigDecimal totalWeight = BigDecimal.ZERO;
        for (Shipment shipment : shipments) {
            statusCounts.merge(shipment.getStatus(), 1L, Long::sum);
            totalWeight = totalWeight.add(shipment.getWeightKg());
        }

        Instant generatedAt = Instant.now();
        String csvContent = buildCsv(reportType, startDateStr, endDateStr, shipments, statusCounts, totalWeight, generatedAt);
        String summaryJson = buildSummaryJson(reportType, startDateStr, endDateStr, shipments.size(), totalWeight, statusCounts, generatedAt);

        String fileName = "shipment-report-exec-" + claimedExecution.executionId() + ".csv";
        JobArtifact artifact = new JobArtifact();
        artifact.setExecutionId(claimedExecution.executionId());
        artifact.setJobId(job.getId());
        artifact.setFileName(fileName);
        artifact.setContentType("text/csv");
        artifact.setFileSizeBytes(csvContent.getBytes(StandardCharsets.UTF_8).length);
        artifact.setCsvContent(csvContent);
        artifact.setSummaryJson(summaryJson);
        artifactRepository.save(artifact);

        return new JobExecutionResult(
                "Generated CSV report '" + fileName + "' (" + shipments.size()
                        + " shipment(s), total weight " + totalWeight + " kg)");
    }

    private List<Shipment> queryShipments(String startDateStr, String endDateStr) {
        if (startDateStr == null && endDateStr == null) {
            return shipmentRepository.findAllByOrderByShippedAtDesc();
        }
        Instant start = startDateStr != null
                ? LocalDate.parse(startDateStr).atStartOfDay(ZoneOffset.UTC).toInstant()
                : Instant.EPOCH;
        Instant end = endDateStr != null
                ? LocalDate.parse(endDateStr).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1)
                : Instant.now().plusSeconds(86400);
        return shipmentRepository.findByShippedAtBetweenOrderByShippedAtDesc(start, end);
    }

    private String buildCsv(
            String reportType,
            String startDate,
            String endDate,
            List<Shipment> shipments,
            Map<String, Long> statusCounts,
            BigDecimal totalWeight,
            Instant generatedAt) {
        StringBuilder sb = new StringBuilder();
        if ("STATUS_SUMMARY".equals(reportType)) {
            sb.append("Status,Shipment Count\n");
            for (Map.Entry<String, Long> entry : statusCounts.entrySet()) {
                sb.append(csvEscape(entry.getKey())).append(',').append(entry.getValue()).append('\n');
            }
        } else {
            sb.append("Tracking ID,Origin City,Destination City,Status,Weight (kg),Carrier Service,Shipped At (UTC),Delivered At (UTC)\n");
            for (Shipment s : shipments) {
                sb.append(csvEscape(s.getTrackingId())).append(',')
                        .append(csvEscape(s.getOriginCity())).append(',')
                        .append(csvEscape(s.getDestinationCity())).append(',')
                        .append(csvEscape(s.getStatus())).append(',')
                        .append(s.getWeightKg()).append(',')
                        .append(csvEscape(s.getCarrierService())).append(',')
                        .append(csvEscape(s.getShippedAt().toString())).append(',')
                        .append(csvEscape(s.getDeliveredAt() != null ? s.getDeliveredAt().toString() : ""))
                        .append('\n');
            }
        }
        sb.append('\n');
        sb.append("Summary Metric,Value\n");
        sb.append("Report Type,").append(csvEscape(reportType)).append('\n');
        sb.append("Start Date,").append(csvEscape(startDate != null ? startDate : "ALL")).append('\n');
        sb.append("End Date,").append(csvEscape(endDate != null ? endDate : "ALL")).append('\n');
        sb.append("Total Shipments,").append(shipments.size()).append('\n');
        sb.append("Total Weight (kg),").append(totalWeight).append('\n');
        sb.append("Generated At (UTC),").append(csvEscape(generatedAt.toString())).append('\n');
        return sb.toString();
    }

    private String buildSummaryJson(
            String reportType,
            String startDate,
            String endDate,
            int totalShipments,
            BigDecimal totalWeight,
            Map<String, Long> statusCounts,
            Instant generatedAt) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("reportType", reportType);
        summary.put("startDate", startDate);
        summary.put("endDate", endDate);
        summary.put("totalShipments", totalShipments);
        summary.put("totalWeightKg", totalWeight);
        summary.put("statusCounts", statusCounts);
        summary.put("generatedAt", generatedAt.toString());
        try {
            return objectMapper.writeValueAsString(summary);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private String csvEscape(String raw) {
        if (raw == null) {
            return "";
        }
        // Prevent CSV formula injection when opened in spreadsheet tools
        String safe = (!raw.isEmpty() && "=+-@".indexOf(raw.charAt(0)) >= 0) ? "'" + raw : raw;
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
