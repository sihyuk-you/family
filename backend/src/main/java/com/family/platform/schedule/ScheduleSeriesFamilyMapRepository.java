package com.family.platform.schedule;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleSeriesFamilyMapRepository extends JpaRepository<ScheduleSeriesFamilyMap, ScheduleSeriesFamilyMapId> {

    List<ScheduleSeriesFamilyMap> findByIdFamilyId(UUID familyId);

    List<ScheduleSeriesFamilyMap> findByIdSeriesId(UUID seriesId);

    boolean existsByIdSeriesIdAndIdFamilyId(UUID seriesId, UUID familyId);

    void deleteByIdSeriesId(UUID seriesId);

    void deleteByIdFamilyId(UUID familyId);
}
