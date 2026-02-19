package com.family.platform.schedule;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleSeriesRepository extends JpaRepository<ScheduleSeries, UUID> {

    Optional<ScheduleSeries> findTopByOrderByUpdatedAtDesc();

    List<ScheduleSeries> findByUpdatedAtAfter(OffsetDateTime threshold);

    List<ScheduleSeries> findByIdIn(Collection<UUID> ids);
}
