package ru.ngueu.servicewatch.web;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.ngueu.servicewatch.dto.AvailabilityResponse;
import ru.ngueu.servicewatch.dto.AvailabilitySummaryResponse;
import ru.ngueu.servicewatch.dto.DowntimePeriodResponse;
import ru.ngueu.servicewatch.dto.HealthCheckResponse;
import ru.ngueu.servicewatch.dto.ServiceResponse;
import ru.ngueu.servicewatch.service.AvailabilityService;
import ru.ngueu.servicewatch.service.MonitoredServiceService;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class MonitoringController {

    private final MonitoredServiceService serviceService;
    private final AvailabilityService availabilityService;

    public MonitoringController(MonitoredServiceService serviceService,
                                AvailabilityService availabilityService) {
        this.serviceService = serviceService;
        this.availabilityService = availabilityService;
    }

    @GetMapping("/services")
    public List<ServiceResponse> services() {
        return serviceService.findAll();
    }

    @GetMapping("/services/{id}")
    public ServiceResponse service(@PathVariable Long id) {
        return serviceService.findById(id);
    }

    @GetMapping("/services/{id}/availability")
    public AvailabilityResponse availability(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return availabilityService.getAvailability(id, from, to);
    }

    @GetMapping("/services/{id}/downtimes")
    public List<DowntimePeriodResponse> downtimes(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return availabilityService.getDowntimes(id, from, to);
    }

    @GetMapping("/services/{id}/checks")
    public List<HealthCheckResponse> checks(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "100") int limit) {
        return availabilityService.getCheckHistory(id, from, to, limit);
    }

    @GetMapping("/availability")
    public AvailabilitySummaryResponse summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return availabilityService.getSummary(from, to);
    }
}
