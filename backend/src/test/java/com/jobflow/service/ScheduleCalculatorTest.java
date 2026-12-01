package com.jobflow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobflow.exception.BadRequestException;
import com.jobflow.model.ScheduleType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ScheduleCalculatorTest {

    @Test
    void validateScheduleInputsAcceptsValidConfigurations() {
        ScheduleCalculator.validateScheduleInputs(ScheduleType.IMMEDIATE, null, null, null);
        ScheduleCalculator.validateScheduleInputs(ScheduleType.ONCE, Instant.parse("2026-12-01T10:00:00Z"), null, null);
        ScheduleCalculator.validateScheduleInputs(ScheduleType.INTERVAL, null, 60, null);
        ScheduleCalculator.validateScheduleInputs(ScheduleType.DAILY, null, null, "09:30");
    }

    @Test
    void validateScheduleInputsRejectsInvalidInputs() {
        assertThatThrownBy(() -> ScheduleCalculator.validateScheduleInputs(ScheduleType.ONCE, null, null, null))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> ScheduleCalculator.validateScheduleInputs(ScheduleType.INTERVAL, null, 4, null))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> ScheduleCalculator.validateScheduleInputs(ScheduleType.DAILY, null, null, "25:99"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void computeInitialNextRunAtCalculatesUtcNextOccurrences() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");

        assertThat(ScheduleCalculator.computeInitialNextRunAt(ScheduleType.IMMEDIATE, null, null, null, now))
                .isNull();

        Instant onceAt = Instant.parse("2026-12-01T12:00:00Z");
        assertThat(ScheduleCalculator.computeInitialNextRunAt(ScheduleType.ONCE, onceAt, null, null, now))
                .isEqualTo(onceAt);

        assertThat(ScheduleCalculator.computeInitialNextRunAt(ScheduleType.INTERVAL, null, 30, null, now))
                .isEqualTo(now);

        assertThat(ScheduleCalculator.computeInitialNextRunAt(ScheduleType.DAILY, null, null, "11:00", now))
                .isEqualTo(Instant.parse("2026-12-01T11:00:00Z"));

        assertThat(ScheduleCalculator.computeInitialNextRunAt(ScheduleType.DAILY, null, null, "09:00", now))
                .isEqualTo(Instant.parse("2026-12-02T09:00:00Z"));
    }

    @Test
    void computeNextRecurringRunSkipsMissedIntervals() {
        Instant oldSlot = Instant.parse("2026-12-01T10:00:00Z");
        Instant now = Instant.parse("2026-12-01T10:01:15Z");

        Instant nextInterval = ScheduleCalculator.computeNextRecurringRun(
                ScheduleType.INTERVAL, oldSlot, 30, null, now);
        assertThat(nextInterval).isEqualTo(Instant.parse("2026-12-01T10:01:30Z"));

        Instant oldDailySlot = Instant.parse("2026-11-28T09:00:00Z");
        Instant nextDaily = ScheduleCalculator.computeNextRecurringRun(
                ScheduleType.DAILY, oldDailySlot, null, "09:00", now);
        assertThat(nextDaily).isEqualTo(Instant.parse("2026-12-02T09:00:00Z"));
    }

    @Test
    void slotKeyTruncatesToSeconds() {
        Instant slot = Instant.parse("2026-12-01T10:00:00.789Z");
        assertThat(ScheduleCalculator.slotKey(ScheduleType.INTERVAL, slot))
                .isEqualTo("INTERVAL:2026-12-01T10:00:00Z");
    }
}
