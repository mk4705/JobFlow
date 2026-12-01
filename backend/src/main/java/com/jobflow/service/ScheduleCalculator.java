package com.jobflow.service;

import com.jobflow.exception.BadRequestException;
import com.jobflow.model.ScheduleType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Pure UTC schedule calculation helper for one-time, interval, and daily recurring jobs.
 */
public final class ScheduleCalculator {

    private static final DateTimeFormatter DAILY_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private ScheduleCalculator() {
    }

    public static void validateScheduleInputs(
            ScheduleType scheduleType, Instant scheduledAt, Integer intervalSeconds, String dailyTime) {
        switch (scheduleType) {
            case IMMEDIATE -> {
                // No extra schedule fields required.
            }
            case ONCE -> {
                if (scheduledAt == null) {
                    throw new BadRequestException("scheduledAt is required when scheduleType is ONCE");
                }
            }
            case INTERVAL -> {
                if (intervalSeconds == null || intervalSeconds < 5 || intervalSeconds > 86400) {
                    throw new BadRequestException("intervalSeconds must be between 5 and 86400 for INTERVAL jobs");
                }
            }
            case DAILY -> parseDailyTime(dailyTime);
        }
    }

    public static LocalTime parseDailyTime(String dailyTime) {
        if (dailyTime == null || dailyTime.isBlank()) {
            throw new BadRequestException("dailyTime (HH:mm in UTC) is required when scheduleType is DAILY");
        }
        try {
            return LocalTime.parse(dailyTime.trim(), DAILY_TIME_FORMAT);
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("dailyTime must use 24-hour HH:mm format (e.g. 09:30)");
        }
    }

    /**
     * Computes the initial next_run_at timestamp for recurring jobs (INTERVAL and DAILY).
     */
    public static Instant computeInitialNextRunAt(
            ScheduleType scheduleType, Instant scheduledAt, Integer intervalSeconds, String dailyTime, Instant now) {
        return switch (scheduleType) {
            case IMMEDIATE -> null;
            case ONCE -> scheduledAt;
            case INTERVAL -> {
                Instant base = scheduledAt != null && scheduledAt.isAfter(now) ? scheduledAt : now;
                yield base.truncatedTo(ChronoUnit.SECONDS);
            }
            case DAILY -> nextDailyOccurrence(parseDailyTime(dailyTime), now);
        };
    }

    /**
     * Computes the next run after a slot has been triggered, skipping any missed past intervals
     * so an offline scheduler restart does not flood duplicate catch-up runs.
     */
    public static Instant computeNextRecurringRun(
            ScheduleType scheduleType,
            Instant currentSlot,
            Integer intervalSeconds,
            String dailyTime,
            Instant now) {
        if (scheduleType == ScheduleType.INTERVAL) {
            long step = intervalSeconds;
            Instant next = currentSlot.plusSeconds(step);
            while (!next.isAfter(now)) {
                next = next.plusSeconds(step);
            }
            return next.truncatedTo(ChronoUnit.SECONDS);
        }
        if (scheduleType == ScheduleType.DAILY) {
            LocalTime targetTime = parseDailyTime(dailyTime);
            Instant candidate = currentSlot.atZone(ZoneOffset.UTC)
                    .toLocalDate()
                    .plusDays(1)
                    .atTime(targetTime)
                    .toInstant(ZoneOffset.UTC);
            while (!candidate.isAfter(now)) {
                candidate = candidate.atZone(ZoneOffset.UTC)
                        .toLocalDate()
                        .plusDays(1)
                        .atTime(targetTime)
                        .toInstant(ZoneOffset.UTC);
            }
            return candidate;
        }
        return null;
    }

    private static Instant nextDailyOccurrence(LocalTime targetTime, Instant now) {
        ZonedDateTime utcNow = now.atZone(ZoneOffset.UTC);
        LocalDate today = utcNow.toLocalDate();
        Instant todayCandidate = today.atTime(targetTime).toInstant(ZoneOffset.UTC);
        if (todayCandidate.isAfter(now)) {
            return todayCandidate;
        }
        return today.plusDays(1).atTime(targetTime).toInstant(ZoneOffset.UTC);
    }

    /**
     * Deterministic key per scheduled timestamp so database uniqueness blocks duplicate executions.
     */
    public static String slotKey(ScheduleType scheduleType, Instant slotTime) {
        return scheduleType.name() + ":" + slotTime.truncatedTo(ChronoUnit.SECONDS).toString();
    }
}
