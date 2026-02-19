package com.family.platform.schedule;

import java.time.LocalDate;
import java.util.List;

public record CalendarDotResponse(LocalDate date, List<String> colors) {
}
