package com.family.platform.schedule;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record UpdateScheduleSeriesRequest(
    @NotBlank @Size(max = 160) String title,
    @NotNull LocalDate startDate,
    LocalTime time,
    @NotNull RepeatType repeatType,
    UUID responsibleUserId,
    String note,
    @NotEmpty List<UUID> familyIds
) {
}
