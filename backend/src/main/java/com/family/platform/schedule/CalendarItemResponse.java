package com.family.platform.schedule;

import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record CalendarItemResponse(
    UUID seriesId,
    String title,
    LocalTime time,
    UUID responsibleUserId,
    String responsibleName,
    String colorHex,
    String note,
    List<UUID> familyIds,
    boolean hasNew
) {
}
