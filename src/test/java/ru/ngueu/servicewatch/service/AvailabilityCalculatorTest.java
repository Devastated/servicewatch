package ru.ngueu.servicewatch.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AvailabilityCalculatorTest {

    private final Instant from = Instant.parse("2026-06-15T00:00:00Z");
    private final Instant to = Instant.parse("2026-06-16T00:00:00Z");

    @Test
    void returnsFullAvailabilityWithoutDowntime() {
        AvailabilityCalculation result = AvailabilityCalculator.calculate(from, to, List.of());
        assertThat(result.totalSeconds()).isEqualTo(86400);
        assertThat(result.downtimeSeconds()).isZero();
        assertThat(result.availabilityPercent()).isEqualTo(100.0);
    }

    @Test
    void calculatesPercentageForSinglePeriod() {
        AvailabilityCalculation result = AvailabilityCalculator.calculate(from, to, List.of(
                new TimeInterval(Instant.parse("2026-06-15T10:00:00Z"),
                        Instant.parse("2026-06-15T11:00:00Z"))));
        assertThat(result.downtimeSeconds()).isEqualTo(3600);
        assertThat(result.availabilityPercent()).isEqualTo(95.83);
        assertThat(result.downtimePeriodsCount()).isEqualTo(1);
    }

    @Test
    void mergesOverlappingIntervals() {
        AvailabilityCalculation result = AvailabilityCalculator.calculate(from, to, List.of(
                new TimeInterval(Instant.parse("2026-06-15T10:00:00Z"),
                        Instant.parse("2026-06-15T12:00:00Z")),
                new TimeInterval(Instant.parse("2026-06-15T11:00:00Z"),
                        Instant.parse("2026-06-15T13:00:00Z"))));
        assertThat(result.downtimeSeconds()).isEqualTo(3 * 3600);
        assertThat(result.downtimePeriodsCount()).isEqualTo(1);
    }

    @Test
    void clipsIntervalsToRequestedRange() {
        AvailabilityCalculation result = AvailabilityCalculator.calculate(from, to, List.of(
                new TimeInterval(Instant.parse("2026-06-14T23:00:00Z"),
                        Instant.parse("2026-06-15T01:00:00Z")),
                new TimeInterval(Instant.parse("2026-06-15T23:00:00Z"),
                        Instant.parse("2026-06-16T02:00:00Z"))));
        assertThat(result.downtimeSeconds()).isEqualTo(2 * 3600);
        assertThat(result.availabilityPercent()).isEqualTo(91.67);
    }

    @Test
    void handlesZeroLengthRange() {
        AvailabilityCalculation result = AvailabilityCalculator.calculate(from, from, List.of(
                new TimeInterval(from, to)));
        assertThat(result.totalSeconds()).isZero();
        assertThat(result.availabilityPercent()).isEqualTo(100.0);
    }
}
