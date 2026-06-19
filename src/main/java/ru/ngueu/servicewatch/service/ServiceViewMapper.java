package ru.ngueu.servicewatch.service;

import org.springframework.stereotype.Component;
import ru.ngueu.servicewatch.domain.HealthCheck;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.dto.ServiceResponse;
import ru.ngueu.servicewatch.repository.HealthCheckRepository;

import java.util.Optional;

@Component
public class ServiceViewMapper {

    private final HealthCheckRepository healthCheckRepository;

    public ServiceViewMapper(HealthCheckRepository healthCheckRepository) {
        this.healthCheckRepository = healthCheckRepository;
    }

    public ServiceResponse toResponse(MonitoredService service) {
        Optional<HealthCheck> latest = healthCheckRepository.findTopByServiceIdOrderByCheckedAtDesc(service.getId());
        return new ServiceResponse(
                service.getId(),
                service.getName(),
                service.getDescription(),
                service.getHealthUrl(),
                service.getTimeoutMillis(),
                service.isActive(),
                service.getCreatedAt(),
                service.getUpdatedAt(),
                latest.map(check -> check.getStatus().name()).orElse(null),
                latest.map(HealthCheck::getCheckedAt).orElse(null),
                latest.map(check -> check.getFailureType().name()).orElse(null),
                latest.map(HealthCheck::getMessage).orElse(null)
        );
    }
}
