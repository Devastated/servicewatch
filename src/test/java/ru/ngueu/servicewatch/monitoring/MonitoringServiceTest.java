package ru.ngueu.servicewatch.monitoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;
import ru.ngueu.servicewatch.domain.Incident;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.repository.HealthCheckRepository;
import ru.ngueu.servicewatch.repository.IncidentRepository;
import ru.ngueu.servicewatch.repository.MonitoredServiceRepository;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonitoringServiceTest {

    @Mock
    private MonitoredServiceRepository serviceRepository;
    @Mock
    private HealthCheckRepository healthCheckRepository;
    @Mock
    private IncidentRepository incidentRepository;
    @Mock
    private HealthProbeClient probeClient;

    @InjectMocks
    private MonitoringService monitoringService;

    @Test
    void opensIncidentOnFirstDownCheck() {
        MonitoredService service = service(1L);
        when(serviceRepository.findById(1L)).thenReturn(Optional.of(service));
        when(probeClient.probe(service)).thenReturn(new ProbeResult(
                HealthStatus.DOWN, 503, 25, FailureType.HTTP_ERROR, "HTTP 503", null));
        when(incidentRepository.findFirstByServiceIdAndEndedAtIsNullOrderByStartedAtDesc(1L))
                .thenReturn(Optional.empty());

        var response = monitoringService.checkService(1L);

        assertThat(response.status()).isEqualTo("DOWN");
        assertThat(response.failureType()).isEqualTo("HTTP_ERROR");
        ArgumentCaptor<Incident> captor = ArgumentCaptor.forClass(Incident.class);
        verify(incidentRepository).save(captor.capture());
        Incident incident = captor.getValue();
        assertThat(incident.getStartedAt()).isNotNull();
        assertThat(incident.getEndedAt()).isNull();
        assertThat(incident.isResolved()).isFalse();
        assertThat(incident.getFailureType()).isEqualTo(FailureType.HTTP_ERROR);
    }

    @Test
    void closesIncidentOnRecovery() {
        MonitoredService service = service(2L);
        Incident open = new Incident(service, Instant.now().minusSeconds(600), FailureType.TIMEOUT, "timeout");
        when(serviceRepository.findById(2L)).thenReturn(Optional.of(service));
        when(probeClient.probe(service)).thenReturn(new ProbeResult(
                HealthStatus.UP, 200, 12, FailureType.NONE, "UP", "{\"status\":\"UP\"}"));
        when(incidentRepository.findFirstByServiceIdAndEndedAtIsNullOrderByStartedAtDesc(2L))
                .thenReturn(Optional.of(open));

        var response = monitoringService.checkService(2L);

        assertThat(response.status()).isEqualTo("UP");
        assertThat(open.getEndedAt()).isNotNull();
        assertThat(open.getDurationSeconds()).isGreaterThanOrEqualTo(600);
        assertThat(open.isResolved()).isTrue();
        verify(incidentRepository).save(open);
    }

    private MonitoredService service(Long id) {
        MonitoredService service = new MonitoredService("test", null,
                "http://localhost:8080/actuator/health", 3000, true);
        service.setId(id);
        return service;
    }
}
