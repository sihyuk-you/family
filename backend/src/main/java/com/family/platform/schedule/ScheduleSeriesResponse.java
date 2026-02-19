package com.family.platform.schedule;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record ScheduleSeriesResponse(
    UUID seriesId,
    String title,
    LocalDate startDate,
    LocalTime time,
    RepeatType repeatType,
    UUID responsibleUserId,
    String note,
    List<UUID> familyIds,
    OffsetDateTime updatedAt
) {
}
