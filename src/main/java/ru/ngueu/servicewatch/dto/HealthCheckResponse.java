package ru.ngueu.servicewatch.dto;

import java.time.Instant;

public record HealthCheckResponse(
        Long id,
        Long serviceId,
        Instant checkedAt,
        String status,
        Integer httpStatus,
        long responseTimeMs,
        String failureType,
        String message
) {
}
