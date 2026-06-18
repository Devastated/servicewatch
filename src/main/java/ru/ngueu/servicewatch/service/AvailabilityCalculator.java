package ru.ngueu.servicewatch.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure availability calculator: merges overlapping downtime intervals, clips them
 * to the requested range and returns the availability percentage.
 */
public final class AvailabilityCalculator {

    private AvailabilityCalculator() {
    }

    public static AvailabilityCalculation calculate(Instant from, Instant to, List<TimeInterval> intervals) {
        long totalSeconds = Math.max(0, Duration.between(from, to).getSeconds());
        if (totalSeconds == 0) {
            return new AvailabilityCalculation(0, 0, 100.0, 0);
        }

        List<TimeInterval> clipped = new ArrayList<>();
        for (TimeInterval interval : intervals) {
            if (interval == null || interval.start() == null || interval.end() == null) {
                continue;
            }
            Instant start = interval.start().isBefore(from) ? from : interval.start();
            Instant end = interval.end().isAfter(to) ? to : interval.end();
            if (start.isBefore(end)) {
                clipped.add(new TimeInterval(start, end));
            }
        }
        clipped.sort(Comparator.comparing(TimeInterval::start));

        long downtimeSeconds = 0;
        int periods = 0;
        Instant currentStart = null;
        Instant currentEnd = null;
        for (TimeInterval interval : clipped) {
            if (currentStart == null) {
                currentStart = interval.start();
                currentEnd = interval.end();
            } else if (!interval.start().isAfter(currentEnd)) {
                if (interval.end().isAfter(currentEnd)) {
                    currentEnd = interval.end();
                }
            } else {
                downtimeSeconds += Duration.between(currentStart, currentEnd).getSeconds();
                periods++;
                currentStart = interval.start();
                currentEnd = interval.end();
            }
        }
        if (currentStart != null) {
            downtimeSeconds += Duration.between(currentStart, currentEnd).getSeconds();
            periods++;
        }

        downtimeSeconds = Math.min(downtimeSeconds, totalSeconds);
        double percent = 100.0 * (totalSeconds - downtimeSeconds) / totalSeconds;
        double rounded = Math.round(percent * 100.0) / 100.0;
        return new AvailabilityCalculation(totalSeconds, downtimeSeconds, rounded, periods);
    }
}
