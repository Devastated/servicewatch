package ru.ngueu.servicewatch.dto;

import java.time.Instant;

public record DowntimePeriodResponse(
        Long serviceId,
        Instant startedAt,
        Instant endedAt,
        long durationSeconds,
        boolean ongoing,
        String failureType,
        String lastError
) {
}
