package ru.ngueu.servicewatch.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ngueu.servicewatch.domain.HealthCheck;
import ru.ngueu.servicewatch.domain.Incident;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.dto.AvailabilityResponse;
import ru.ngueu.servicewatch.dto.AvailabilitySummaryResponse;
import ru.ngueu.servicewatch.dto.DowntimePeriodResponse;
import ru.ngueu.servicewatch.dto.HealthCheckResponse;
import ru.ngueu.servicewatch.exception.BadRequestException;
import ru.ngueu.servicewatch.exception.NotFoundException;
import ru.ngueu.servicewatch.repository.HealthCheckRepository;
import ru.ngueu.servicewatch.repository.IncidentRepository;
import ru.ngueu.servicewatch.repository.MonitoredServiceRepository;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

@Service
public class AvailabilityService {

    private static final int MAX_RANGE_DAYS = 366;

    private final MonitoredServiceRepository serviceRepository;
    private final IncidentRepository incidentRepository;
    private final HealthCheckRepository healthCheckRepository;

    public AvailabilityService(MonitoredServiceRepository serviceRepository,
                               IncidentRepository incidentRepository,
                               HealthCheckRepository healthCheckRepository) {
        this.serviceRepository = serviceRepository;
        this.incidentRepository = incidentRepository;
        this.healthCheckRepository = healthCheckRepository;
    }

    @Transactional(readOnly = true)
    public AvailabilityResponse getAvailability(Long serviceId, Instant from, Instant to) {
        Range range = normalize(from, to);
        MonitoredService service = getService(serviceId);
        Instant now = Instant.now();
        Instant monitoredFrom = max(range.from, service.getCreatedAt());
        Instant monitoredTo = min(range.to, now);
        if (monitoredTo.isBefore(monitoredFrom)) {
            monitoredTo = monitoredFrom;
        }

        List<Incident> incidents = incidentRepository.findOverlapping(serviceId, range.from, range.to);
        List<TimeInterval> intervals = intervals(incidents, monitoredFrom, monitoredTo, now);
        AvailabilityCalculation calculation = AvailabilityCalculator.calculate(monitoredFrom, monitoredTo, intervals);
        Optional<HealthCheck> latest = healthCheckRepository.findTopByServiceIdOrderByCheckedAtDesc(serviceId);

        Double percent = calculation.totalSeconds() == 0 ? null : calculation.availabilityPercent();
        return new AvailabilityResponse(
                service.getId(),
                service.getName(),
                range.from,
                range.to,
                monitoredFrom,
                monitoredTo,
                calculation.totalSeconds(),
                calculation.downtimeSeconds(),
                percent,
                calculation.downtimePeriodsCount(),
                latest.map(check -> check.getStatus().name()).orElse(null),
                latest.map(HealthCheck::getCheckedAt).orElse(null)
        );
    }

    @Transactional(readOnly = true)
    public AvailabilitySummaryResponse getSummary(Instant from, Instant to) {
        Range range = normalize(from, to);
        List<AvailabilityResponse> services = serviceRepository.findAllByOrderByNameAsc().stream()
                .map(service -> getAvailability(service.getId(), range.from, range.to))
                .toList();
        List<Double> values = services.stream()
                .map(AvailabilityResponse::availabilityPercent)
                .filter(value -> value != null)
                .toList();
        Double average = values.isEmpty() ? null
                : Math.round(values.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 100.0) / 100.0;
        return new AvailabilitySummaryResponse(range.from, range.to, services.size(), values.size(),
                average, services);
    }

    @Transactional(readOnly = true)
    public List<DowntimePeriodResponse> getDowntimes(Long serviceId, Instant from, Instant to) {
        Range range = normalize(from, to);
        getService(serviceId);
        Instant now = Instant.now();
        return incidentRepository.findOverlapping(serviceId, range.from, range.to).stream()
                .map(incident -> toDowntime(serviceId, incident, range, now))
                .filter(period -> period.durationSeconds() > 0 || period.ongoing())
                .toList();
    }

    @Transactional(readOnly = true)
    public List<HealthCheckResponse> getCheckHistory(Long serviceId, Instant from, Instant to, int limit) {
        Range range = normalize(from, to);
        getService(serviceId);
        int safeLimit = Math.max(1, Math.min(limit, 1000));
        return healthCheckRepository
                .findByServiceIdAndCheckedAtBetweenOrderByCheckedAtDesc(serviceId, range.from, range.to,
                        PageRequest.of(0, safeLimit))
                .stream()
                .map(check -> new HealthCheckResponse(
                        check.getId(),
                        check.getService().getId(),
                        check.getCheckedAt(),
                        check.getStatus().name(),
                        check.getHttpStatus(),
                        check.getResponseTimeMs(),
                        check.getFailureType().name(),
                        check.getMessage()))
                .toList();
    }

    private DowntimePeriodResponse toDowntime(Long serviceId, Incident incident, Range range, Instant now) {
        Instant start = max(incident.getStartedAt(), range.from);
        Instant end = incident.getEndedAt() == null ? null : min(incident.getEndedAt(), range.to);
        Instant effectiveEnd = end == null ? min(range.to, now) : end;
        long duration = Math.max(0, Duration.between(start, effectiveEnd).getSeconds());
        return new DowntimePeriodResponse(
                serviceId,
                start,
                end,
                duration,
                incident.getEndedAt() == null,
                incident.getFailureType().name(),
                incident.getLastError()
        );
    }

    private List<TimeInterval> intervals(List<Incident> incidents, Instant from, Instant to, Instant now) {
        return incidents.stream()
                .map(incident -> {
                    Instant start = max(incident.getStartedAt(), from);
                    Instant end = min(incident.getEndedAt() == null ? now : incident.getEndedAt(), to);
                    return new TimeInterval(start, end);
                })
                .filter(interval -> interval.start().isBefore(interval.end()))
                .toList();
    }

    private MonitoredService getService(Long serviceId) {
        return serviceRepository.findById(serviceId)
                .orElseThrow(() -> new NotFoundException("Сервис с id=" + serviceId + " не найден"));
    }

    private Range normalize(Instant from, Instant to) {
        Instant now = Instant.now();
        Instant normalizedFrom = from == null ? now.minus(24, ChronoUnit.HOURS) : from;
        Instant normalizedTo = to == null ? now : to;
        if (!normalizedFrom.isBefore(normalizedTo)) {
            throw new BadRequestException("Начало периода должно быть раньше окончания");
        }
        if (Duration.between(normalizedFrom, normalizedTo).toDays() > MAX_RANGE_DAYS) {
            throw new BadRequestException("Максимальный период запроса — " + MAX_RANGE_DAYS + " дней");
        }
        return new Range(normalizedFrom, normalizedTo);
    }

    private Instant max(Instant a, Instant b) {
        return a.isAfter(b) ? a : b;
    }

    private Instant min(Instant a, Instant b) {
        return a.isBefore(b) ? a : b;
    }

    private record Range(Instant from, Instant to) {
    }
}
