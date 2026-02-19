package com.family.platform.schedule;

import java.time.LocalDate;
import java.util.List;

public record CalendarResponse(
    String month,
    LocalDate selectedDate,
    List<CalendarDotResponse> dots,
    List<CalendarItemResponse> items
) {
}
