package com.family.platform.schedule;

import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.security.AuthFacade;
import com.family.platform.users.AppUserRepository;
import com.family.platform.users.UserFamilyColorRepository;
import com.family.platform.users.UserFamilyLastSeen;
import com.family.platform.users.UserFamilyLastSeenRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ScheduleController {

    private final FamilyAccessGuard familyAccessGuard;
    private final AuthFacade authFacade;
    private final ScheduleSeriesRepository scheduleSeriesRepository;
    private final ScheduleSeriesFamilyMapRepository scheduleSeriesFamilyMapRepository;
    private final AppUserRepository appUserRepository;
    private final UserFamilyColorRepository userFamilyColorRepository;
    private final UserFamilyLastSeenRepository userFamilyLastSeenRepository;

    public ScheduleController(
        FamilyAccessGuard familyAccessGuard,
        AuthFacade authFacade,
        ScheduleSeriesRepository scheduleSeriesRepository,
        ScheduleSeriesFamilyMapRepository scheduleSeriesFamilyMapRepository,
        AppUserRepository appUserRepository,
        UserFamilyColorRepository userFamilyColorRepository,
        UserFamilyLastSeenRepository userFamilyLastSeenRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.authFacade = authFacade;
        this.scheduleSeriesRepository = scheduleSeriesRepository;
        this.scheduleSeriesFamilyMapRepository = scheduleSeriesFamilyMapRepository;
        this.appUserRepository = appUserRepository;
        this.userFamilyColorRepository = userFamilyColorRepository;
        this.userFamilyLastSeenRepository = userFamilyLastSeenRepository;
    }

    @GetMapping("/families/{familyId}/calendar")
    public CalendarResponse getCalendar(
        @PathVariable UUID familyId,
        @RequestParam String month,
        @RequestParam(required = false) LocalDate day
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        YearMonth ym;
        try {
            ym = YearMonth.parse(month);
        } catch (Exception e) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_MONTH", "month는 YYYY-MM 형식이어야 합니다.");
        }

        LocalDate selectedDate = day == null ? LocalDate.now() : day;
        List<ScheduleSeries> seriesList = findSeriesForFamily(familyId);

        Map<UUID, List<UUID>> seriesFamilyMap = new HashMap<>();
        for (ScheduleSeries series : seriesList) {
            List<UUID> familyIds = scheduleSeriesFamilyMapRepository.findByIdSeriesId(series.getId()).stream()
                .map(map -> map.getId().getFamilyId())
                .toList();
            seriesFamilyMap.put(series.getId(), familyIds);
        }

        List<CalendarDotResponse> dots = buildDots(ym, seriesList, familyId);

        OffsetDateTime seenAt = userFamilyLastSeenRepository.findByIdUserIdAndIdFamilyId(authFacade.currentUserId(), familyId)
            .map(UserFamilyLastSeen::getLastSeenCalendarAt)
            .orElse(null);

        List<CalendarItemResponse> items = seriesList.stream()
            .filter(series -> occursOnDate(series, selectedDate))
            .map(series -> toCalendarItem(series, familyId, seriesFamilyMap.getOrDefault(series.getId(), List.of()), seenAt))
            .sorted(
                Comparator.comparing((CalendarItemResponse item) -> item.time() == null ? LocalTime.MAX : item.time())
                    .thenComparing(CalendarItemResponse::title)
            )
            .toList();

        return new CalendarResponse(ym.toString(), selectedDate, dots, items);
    }

    @PostMapping("/schedules/series")
    @Transactional
    public ScheduleSeriesResponse create(@Valid @RequestBody CreateScheduleSeriesRequest request) {
        request.familyIds().forEach(familyAccessGuard::requireFamilyAccess);

        ScheduleSeries series = new ScheduleSeries();
        UUID currentUserId = authFacade.currentUserId();
        applySeriesFields(series, request.title(), request.startDate(), request.time(), request.repeatType(), request.responsibleUserId(), request.note(), currentUserId);

        ScheduleSeries saved = scheduleSeriesRepository.save(series);
        request.familyIds().forEach(familyId -> {
            ScheduleSeriesFamilyMap map = new ScheduleSeriesFamilyMap();
            map.setId(new ScheduleSeriesFamilyMapId(saved.getId(), familyId));
            scheduleSeriesFamilyMapRepository.save(map);
        });

        return toSeriesResponse(saved);
    }

    @GetMapping("/schedules/series/{seriesId}")
    public ScheduleSeriesResponse getSeries(@PathVariable UUID seriesId) {
        ScheduleSeries series = scheduleSeriesRepository.findById(seriesId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "SCHEDULE_NOT_FOUND", "일정 시리즈를 찾을 수 없습니다."));
        requireAnySeriesAccess(seriesId);
        return toSeriesResponse(series);
    }

    @PutMapping("/schedules/series/{seriesId}")
    @Transactional
    public ScheduleSeriesResponse update(
        @PathVariable UUID seriesId,
        @Valid @RequestBody UpdateScheduleSeriesRequest request
    ) {
        ScheduleSeries series = scheduleSeriesRepository.findById(seriesId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "SCHEDULE_NOT_FOUND", "일정 시리즈를 찾을 수 없습니다."));
        requireAnySeriesAccess(seriesId);
        request.familyIds().forEach(familyAccessGuard::requireFamilyAccess);

        applySeriesFields(series, request.title(), request.startDate(), request.time(), request.repeatType(), request.responsibleUserId(), request.note(), authFacade.currentUserId());
        ScheduleSeries saved = scheduleSeriesRepository.save(series);

        scheduleSeriesFamilyMapRepository.deleteByIdSeriesId(seriesId);
        request.familyIds().forEach(familyId -> {
            ScheduleSeriesFamilyMap map = new ScheduleSeriesFamilyMap();
            map.setId(new ScheduleSeriesFamilyMapId(seriesId, familyId));
            scheduleSeriesFamilyMapRepository.save(map);
        });

        return toSeriesResponse(saved);
    }

    @DeleteMapping("/schedules/series/{seriesId}")
    @Transactional
    public ResponseEntity<Void> delete(@PathVariable UUID seriesId) {
        ScheduleSeries series = scheduleSeriesRepository.findById(seriesId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "SCHEDULE_NOT_FOUND", "일정 시리즈를 찾을 수 없습니다."));
        requireAnySeriesAccess(seriesId);

        scheduleSeriesFamilyMapRepository.deleteByIdSeriesId(seriesId);
        scheduleSeriesRepository.delete(series);

        return ResponseEntity.noContent().build();
    }

    private void applySeriesFields(
        ScheduleSeries series,
        String title,
        LocalDate startDate,
        LocalTime time,
        RepeatType repeatType,
        UUID responsibleUserId,
        String note,
        UUID currentUserId
    ) {
        if (responsibleUserId != null && !appUserRepository.existsById(responsibleUserId)) {
            throw new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "담당 사용자를 찾을 수 없습니다.");
        }

        series.setTitle(title.trim());
        series.setStartDate(startDate);
        series.setTimeValue(time);
        series.setRepeatType(repeatType);
        series.setResponsibleUserId(responsibleUserId);
        series.setNote(note);
        if (series.getCreatedBy() == null) {
            series.setCreatedBy(currentUserId);
        }
        series.setUpdatedBy(currentUserId);
    }

    private List<ScheduleSeries> findSeriesForFamily(UUID familyId) {
        List<UUID> seriesIds = scheduleSeriesFamilyMapRepository.findByIdFamilyId(familyId).stream()
            .map(map -> map.getId().getSeriesId())
            .toList();
        if (seriesIds.isEmpty()) {
            return List.of();
        }
        return scheduleSeriesRepository.findByIdIn(seriesIds);
    }

    private List<CalendarDotResponse> buildDots(YearMonth month, List<ScheduleSeries> seriesList, UUID familyId) {
        List<CalendarDotResponse> result = new ArrayList<>();
        List<ScheduleSeries> sortedSeries = seriesList.stream()
            .sorted(
                Comparator.comparing((ScheduleSeries series) -> series.getTimeValue() == null ? LocalTime.MAX : series.getTimeValue())
                    .thenComparing(ScheduleSeries::getTitle)
            )
            .toList();

        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate date = month.atDay(day);
            List<String> colors = new ArrayList<>();
            for (ScheduleSeries series : sortedSeries) {
                if (colors.size() >= 4) {
                    break;
                }
                if (occursOnDate(series, date)) {
                    colors.add(resolveColor(series.getResponsibleUserId(), familyId));
                }
            }

            if (!colors.isEmpty()) {
                result.add(new CalendarDotResponse(date, colors));
            }
        }

        return result;
    }

    private CalendarItemResponse toCalendarItem(
        ScheduleSeries series,
        UUID familyId,
        List<UUID> families,
        OffsetDateTime seenAt
    ) {
        UUID responsibleUserId = series.getResponsibleUserId();
        String name = responsibleUserId == null ? "미지정" : appUserRepository.findById(responsibleUserId)
            .map(user -> user.getNickname() == null || user.getNickname().isBlank() ? user.getName() : user.getNickname())
            .orElse("미지정");

        boolean hasNew = seenAt != null && series.getUpdatedAt().isAfter(seenAt);

        return new CalendarItemResponse(
            series.getId(),
            series.getTitle(),
            series.getTimeValue(),
            responsibleUserId,
            name,
            resolveColor(responsibleUserId, familyId),
            series.getNote(),
            families,
            hasNew
        );
    }

    private String resolveColor(UUID userId, UUID familyId) {
        if (userId == null) {
            return "#9ca3af";
        }

        return userFamilyColorRepository.findByIdUserIdAndIdFamilyId(userId, familyId)
            .map(color -> color.getColorHex())
            .orElse("#3b82f6");
    }

    private boolean occursOnDate(ScheduleSeries series, LocalDate date) {
        LocalDate start = series.getStartDate();
        if (date.isBefore(start)) {
            return false;
        }

        return switch (series.getRepeatType()) {
            case NONE -> date.isEqual(start);
            case WEEKLY -> date.getDayOfWeek() == start.getDayOfWeek();
            case MONTHLY -> date.getDayOfMonth() == Math.min(start.getDayOfMonth(), date.lengthOfMonth());
            case YEARLY -> {
                int targetDay = Math.min(start.getDayOfMonth(), date.lengthOfMonth());
                yield date.getMonth() == start.getMonth() && date.getDayOfMonth() == targetDay;
            }
        };
    }

    private void requireAnySeriesAccess(UUID seriesId) {
        List<UUID> familyIds = scheduleSeriesFamilyMapRepository.findByIdSeriesId(seriesId).stream()
            .map(map -> map.getId().getFamilyId())
            .collect(Collectors.toList());

        boolean hasAny = false;
        for (UUID familyId : familyIds) {
            try {
                familyAccessGuard.requireFamilyAccess(familyId);
                hasAny = true;
                break;
            } catch (AppException ignored) {
            }
        }

        if (!hasAny) {
            throw new AppException(HttpStatus.FORBIDDEN, "NO_FAMILY_ACCESS", "해당 일정에 접근할 수 없습니다.");
        }
    }

    private ScheduleSeriesResponse toSeriesResponse(ScheduleSeries series) {
        List<UUID> families = scheduleSeriesFamilyMapRepository.findByIdSeriesId(series.getId()).stream()
            .map(map -> map.getId().getFamilyId())
            .toList();

        return new ScheduleSeriesResponse(
            series.getId(),
            series.getTitle(),
            series.getStartDate(),
            series.getTimeValue(),
            series.getRepeatType(),
            series.getResponsibleUserId(),
            series.getNote(),
            families,
            series.getUpdatedAt()
        );
    }
}
