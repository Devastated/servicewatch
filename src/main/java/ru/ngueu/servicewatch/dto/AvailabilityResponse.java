package ru.ngueu.servicewatch.dto;

import java.time.Instant;

public record AvailabilityResponse(
        Long serviceId,
        String serviceName,
        Instant from,
        Instant to,
        Instant monitoredFrom,
        Instant monitoredTo,
        long totalSeconds,
        long downtimeSeconds,
        Double availabilityPercent,
        int downtimePeriodsCount,
        String currentStatus,
        Instant lastCheckedAt
) {
}
