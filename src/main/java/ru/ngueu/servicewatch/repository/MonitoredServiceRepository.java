package ru.ngueu.servicewatch.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.ngueu.servicewatch.domain.MonitoredService;

import java.util.List;

public interface MonitoredServiceRepository extends JpaRepository<MonitoredService, Long> {

    List<MonitoredService> findAllByOrderByNameAsc();

    List<MonitoredService> findByActiveTrueOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
