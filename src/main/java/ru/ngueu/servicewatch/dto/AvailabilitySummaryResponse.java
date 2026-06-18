package ru.ngueu.servicewatch.dto;

import java.time.Instant;
import java.util.List;

public record AvailabilitySummaryResponse(
        Instant from,
        Instant to,
        int serviceCount,
        int servicesWithData,
        Double averageAvailabilityPercent,
        List<AvailabilityResponse> services
) {
}
