package ru.ngueu.servicewatch.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.dto.ServiceRequest;
import ru.ngueu.servicewatch.dto.ServiceResponse;
import ru.ngueu.servicewatch.exception.BadRequestException;
import ru.ngueu.servicewatch.exception.ConflictException;
import ru.ngueu.servicewatch.exception.NotFoundException;
import ru.ngueu.servicewatch.repository.HealthCheckRepository;
import ru.ngueu.servicewatch.repository.IncidentRepository;
import ru.ngueu.servicewatch.repository.MonitoredServiceRepository;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

@Service
public class MonitoredServiceService {

    private final MonitoredServiceRepository serviceRepository;
    private final HealthCheckRepository healthCheckRepository;
    private final IncidentRepository incidentRepository;
    private final ServiceViewMapper viewMapper;

    public MonitoredServiceService(MonitoredServiceRepository serviceRepository,
                                   HealthCheckRepository healthCheckRepository,
                                   IncidentRepository incidentRepository,
                                   ServiceViewMapper viewMapper) {
        this.serviceRepository = serviceRepository;
        this.healthCheckRepository = healthCheckRepository;
        this.incidentRepository = incidentRepository;
        this.viewMapper = viewMapper;
    }

    @Transactional(readOnly = true)
    public List<ServiceResponse> findAll() {
        return serviceRepository.findAllByOrderByNameAsc().stream()
                .map(viewMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ServiceResponse findById(Long id) {
        return viewMapper.toResponse(getEntity(id));
    }

    @Transactional
    public ServiceResponse create(ServiceRequest request) {
        String name = request.name().trim();
        if (serviceRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Сервис с названием «" + name + "» уже существует");
        }
        MonitoredService service = new MonitoredService();
        apply(service, request);
        return viewMapper.toResponse(serviceRepository.save(service));
    }

    @Transactional
    public ServiceResponse update(Long id, ServiceRequest request) {
        MonitoredService service = getEntity(id);
        String name = request.name().trim();
        if (serviceRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("Сервис с названием «" + name + "» уже существует");
        }
        apply(service, request);
        return viewMapper.toResponse(serviceRepository.save(service));
    }

    @Transactional
    public ServiceResponse setActive(Long id, boolean active) {
        MonitoredService service = getEntity(id);
        service.setActive(active);
        return viewMapper.toResponse(serviceRepository.save(service));
    }

    @Transactional
    public void delete(Long id) {
        MonitoredService service = getEntity(id);
        incidentRepository.deleteByServiceId(id);
        healthCheckRepository.deleteByServiceId(id);
        serviceRepository.delete(service);
    }

    @Transactional(readOnly = true)
    public MonitoredService getEntity(Long id) {
        return serviceRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Сервис с id=" + id + " не найден"));
    }

    private void apply(MonitoredService service, ServiceRequest request) {
        service.setName(request.name().trim());
        service.setDescription(request.description() == null ? null : request.description().trim());
        service.setHealthUrl(normalizeUrl(request.healthUrl()));
        service.setTimeoutMillis(request.timeoutMillis() == null ? 3000 : request.timeoutMillis());
        service.setActive(request.active() == null ? service.isActive() : request.active());
    }

    private String normalizeUrl(String value) {
        String url = value.trim();
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null) {
                throw new BadRequestException("URL проверки должен быть абсолютным http(s)-адресом");
            }
            return uri.toString();
        } catch (URISyntaxException ex) {
            throw new BadRequestException("Некорректный URL проверки: " + ex.getMessage());
        }
    }
}
