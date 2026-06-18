package ru.ngueu.servicewatch.monitoring;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.ngueu.servicewatch.config.MonitoringProperties;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.repository.MonitoredServiceRepository;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Component
public class MonitoringScheduler {

    private static final Logger log = LoggerFactory.getLogger(MonitoringScheduler.class);

    private final MonitoredServiceRepository serviceRepository;
    private final MonitoringService monitoringService;
    private final MonitoringProperties properties;
    private final Executor monitoringExecutor;

    public MonitoringScheduler(MonitoredServiceRepository serviceRepository,
                                MonitoringService monitoringService,
                                MonitoringProperties properties,
                                @Qualifier("monitoringExecutor") Executor monitoringExecutor) {
        this.serviceRepository = serviceRepository;
        this.monitoringService = monitoringService;
        this.properties = properties;
        this.monitoringExecutor = monitoringExecutor;
    }

    @Scheduled(cron = "${servicewatch.monitoring.cron:0 */1 * * * *}")
    public void collectMetrics() {
        if (!properties.isEnabled()) {
            return;
        }
        List<MonitoredService> services = serviceRepository.findByActiveTrueOrderByNameAsc();
        if (services.isEmpty()) {
            return;
        }
        log.info("Starting scheduled health checks for {} service(s)", services.size());
        List<CompletableFuture<Void>> tasks = services.stream()
                .map(service -> CompletableFuture.runAsync(() -> checkSafely(service.getId()), monitoringExecutor))
                .toList();
        CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).join();
    }

    @Scheduled(cron = "${servicewatch.monitoring.cleanup-cron:0 0 3 * * *}")
    public void cleanupOldChecks() {
        if (!properties.isEnabled()) {
            return;
        }
        monitoringService.cleanupOldChecks(properties.getRetentionDays());
    }

    private void checkSafely(Long serviceId) {
        try {
            monitoringService.checkService(serviceId);
        } catch (Exception ex) {
            log.error("Scheduled health check failed for service {}", serviceId, ex);
        }
    }
}
