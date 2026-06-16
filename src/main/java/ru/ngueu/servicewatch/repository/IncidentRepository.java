package ru.ngueu.servicewatch.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ru.ngueu.servicewatch.domain.Incident;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    Optional<Incident> findFirstByServiceIdAndEndedAtIsNullOrderByStartedAtDesc(Long serviceId);

    @Query("""
            select i from Incident i
            where i.service.id = :serviceId
              and i.startedAt < :to
              and (i.endedAt is null or i.endedAt > :from)
            order by i.startedAt asc
            """)
    List<Incident> findOverlapping(@Param("serviceId") Long serviceId,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    @Modifying
    @Query("delete from Incident i where i.service.id = :serviceId")
    int deleteByServiceId(@Param("serviceId") Long serviceId);
}
