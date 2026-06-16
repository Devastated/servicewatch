package ru.ngueu.servicewatch.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ngueu.servicewatch.domain.HealthCheck;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface HealthCheckRepository extends JpaRepository<HealthCheck, Long> {

    Optional<HealthCheck> findTopByServiceIdOrderByCheckedAtDesc(Long serviceId);

    List<HealthCheck> findByServiceIdAndCheckedAtBetweenOrderByCheckedAtDesc(
            Long serviceId, Instant from, Instant to, Pageable pageable);

    long deleteByCheckedAtBefore(Instant cutoff);

    @Modifying
    @Query("delete from HealthCheck h where h.service.id = :serviceId")
    int deleteByServiceId(@Param("serviceId") Long serviceId);
}
