package ru.ngueu.servicewatch.monitoring;

import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;

public record ProbeResult(
        HealthStatus status,
        Integer httpStatus,
        long responseTimeMs,
        FailureType failureType,
        String message,
        String rawResponse
) {
}
