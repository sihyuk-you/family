package com.family.platform.schedule;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "schedule_series_family_map")
@Getter
@Setter
@NoArgsConstructor
public class ScheduleSeriesFamilyMap {

    @EmbeddedId
    private ScheduleSeriesFamilyMapId id;
}
