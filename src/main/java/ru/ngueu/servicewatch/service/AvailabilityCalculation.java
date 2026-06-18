package ru.ngueu.servicewatch.service;

public record AvailabilityCalculation(
        long totalSeconds,
        long downtimeSeconds,
        double availabilityPercent,
        int downtimePeriodsCount
) {
}
