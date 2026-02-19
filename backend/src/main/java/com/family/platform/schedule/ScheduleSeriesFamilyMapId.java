package com.family.platform.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode
public class ScheduleSeriesFamilyMapId implements Serializable {

    @Column(name = "series_id", nullable = false)
    private UUID seriesId;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    public ScheduleSeriesFamilyMapId(UUID seriesId, UUID familyId) {
        this.seriesId = seriesId;
        this.familyId = familyId;
    }
}
