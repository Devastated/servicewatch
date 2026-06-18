package ru.ngueu.servicewatch.monitoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ngueu.servicewatch.domain.HealthCheck;
import ru.ngueu.servicewatch.domain.HealthStatus;
import ru.ngueu.servicewatch.domain.Incident;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.dto.HealthCheckResponse;
import ru.ngueu.servicewatch.exception.NotFoundException;
import ru.ngueu.servicewatch.repository.HealthCheckRepository;
import ru.ngueu.servicewatch.repository.IncidentRepository;
import ru.ngueu.servicewatch.repository.MonitoredServiceRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class MonitoringService {

    private static final Logger log = LoggerFactory.getLogger(MonitoringService.class);

    private final MonitoredServiceRepository serviceRepository;
    private final HealthCheckRepository healthCheckRepository;
    private final IncidentRepository incidentRepository;
    private final HealthProbeClient probeClient;
    private final ConcurrentHashMap<Long, ReentrantLock> serviceLocks = new ConcurrentHashMap<>();

    public MonitoringService(MonitoredServiceRepository serviceRepository,
                             HealthCheckRepository healthCheckRepository,
                             IncidentRepository incidentRepository,
                             HealthProbeClient probeClient) {
        this.serviceRepository = serviceRepository;
        this.healthCheckRepository = healthCheckRepository;
        this.incidentRepository = incidentRepository;
        this.probeClient = probeClient;
    }

    /**
     * Runs one health probe, stores the result and opens/closes an incident if needed.
     * The per-service lock prevents concurrent manual and scheduled checks from creating
     * two open incidents at the same time.
     */
    @Transactional
    public HealthCheckResponse checkService(Long serviceId) {
        ReentrantLock lock = serviceLocks.computeIfAbsent(serviceId, id -> new ReentrantLock());
        lock.lock();
        try {
            MonitoredService service = serviceRepository.findById(serviceId)
                    .orElseThrow(() -> new NotFoundException("Сервис с id=" + serviceId + " не найден"));

            ProbeResult result = probeClient.probe(service);
            Instant checkedAt = Instant.now();
            HealthCheck check = new HealthCheck(
                    service,
                    checkedAt,
                    result.status(),
                    result.httpStatus(),
                    result.responseTimeMs(),
                    result.failureType(),
                    truncate(result.message(), 1000),
                    truncate(result.rawResponse(), 4000)
            );
            healthCheckRepository.save(check);
            updateIncident(service, result, checkedAt);

            log.debug("Checked service {} ({}): {} / {}", service.getId(), service.getName(),
                    result.status(), result.failureType());
            return toResponse(check);
        } finally {
            lock.unlock();
        }
    }

    private void updateIncident(MonitoredService service, ProbeResult result, Instant checkedAt) {
        Incident openIncident = incidentRepository
                .findFirstByServiceIdAndEndedAtIsNullOrderByStartedAtDesc(service.getId())
                .orElse(null);

        if (result.status() == HealthStatus.UP) {
            if (openIncident != null) {
                openIncident.setEndedAt(checkedAt);
                openIncident.setDurationSeconds(Math.max(0,
                        Duration.between(openIncident.getStartedAt(), checkedAt).getSeconds()));
                openIncident.setResolved(true);
                incidentRepository.save(openIncident);
            }
            return;
        }

        if (openIncident == null) {
            Incident incident = new Incident(service, checkedAt, result.failureType(),
                    truncate(result.message(), 1000));
            incidentRepository.save(incident);
        } else {
            openIncident.setFailureType(result.failureType());
            openIncident.setLastError(truncate(result.message(), 1000));
            incidentRepository.save(openIncident);
        }
    }

    @Transactional
    public int cleanupOldChecks(int retentionDays) {
        Instant cutoff = Instant.now().minus(Duration.ofDays(Math.max(1, retentionDays)));
        long deleted = healthCheckRepository.deleteByCheckedAtBefore(cutoff);
        if (deleted > 0) {
            log.info("Deleted {} health checks older than {}", deleted, cutoff);
        }
        return (int) deleted;
    }

    private HealthCheckResponse toResponse(HealthCheck check) {
        return new HealthCheckResponse(
                check.getId(),
                check.getService().getId(),
                check.getCheckedAt(),
                check.getStatus().name(),
                check.getHttpStatus(),
                check.getResponseTimeMs(),
                check.getFailureType().name(),
                check.getMessage()
        );
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
