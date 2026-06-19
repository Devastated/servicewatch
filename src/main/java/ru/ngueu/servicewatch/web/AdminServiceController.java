package ru.ngueu.servicewatch.web;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.ngueu.servicewatch.dto.HealthCheckResponse;
import ru.ngueu.servicewatch.dto.ServiceRequest;
import ru.ngueu.servicewatch.dto.ServiceResponse;
import ru.ngueu.servicewatch.monitoring.MonitoringService;
import ru.ngueu.servicewatch.service.MonitoredServiceService;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/services")
public class AdminServiceController {

    private final MonitoredServiceService serviceService;
    private final MonitoringService monitoringService;

    public AdminServiceController(MonitoredServiceService serviceService,
                                  MonitoringService monitoringService) {
        this.serviceService = serviceService;
        this.monitoringService = monitoringService;
    }

    @GetMapping
    public List<ServiceResponse> list() {
        return serviceService.findAll();
    }

    @GetMapping("/{id}")
    public ServiceResponse get(@PathVariable Long id) {
        return serviceService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ServiceResponse create(@Valid @RequestBody ServiceRequest request) {
        return serviceService.create(request);
    }

    @PutMapping("/{id}")
    public ServiceResponse update(@PathVariable Long id, @Valid @RequestBody ServiceRequest request) {
        return serviceService.update(id, request);
    }

    @PatchMapping("/{id}/active")
    public ServiceResponse setActive(@PathVariable Long id, @RequestParam boolean active) {
        return serviceService.setActive(id, active);
    }

    @PostMapping("/{id}/check")
    public HealthCheckResponse checkNow(@PathVariable Long id) {
        return monitoringService.checkService(id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        serviceService.delete(id);
    }
}
