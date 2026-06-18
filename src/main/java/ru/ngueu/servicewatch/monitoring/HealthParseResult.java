package ru.ngueu.servicewatch.monitoring;

import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;

public record HealthParseResult(HealthStatus status, FailureType failureType, String message) {
}
