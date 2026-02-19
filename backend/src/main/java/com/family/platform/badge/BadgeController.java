package com.family.platform.badge;

import com.family.platform.chat.Message;
import com.family.platform.chat.MessageRepository;
import com.family.platform.chat.Room;
import com.family.platform.chat.RoomMemberRepository;
import com.family.platform.chat.RoomRepository;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.info.FamilyInfoItem;
import com.family.platform.info.FamilyInfoItemRepository;
import com.family.platform.photo.Photo;
import com.family.platform.photo.PhotoFamilyMapRepository;
import com.family.platform.photo.PhotoRepository;
import com.family.platform.schedule.ScheduleSeries;
import com.family.platform.schedule.ScheduleSeriesFamilyMapRepository;
import com.family.platform.schedule.ScheduleSeriesRepository;
import com.family.platform.security.AuthFacade;
import com.family.platform.users.UserFamilyLastSeen;
import com.family.platform.users.UserFamilyLastSeenId;
import com.family.platform.users.UserFamilyLastSeenRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class BadgeController {

    private final FamilyAccessGuard familyAccessGuard;
    private final AuthFacade authFacade;
    private final UserFamilyLastSeenRepository userFamilyLastSeenRepository;
    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final MessageRepository messageRepository;
    private final PhotoFamilyMapRepository photoFamilyMapRepository;
    private final PhotoRepository photoRepository;
    private final ScheduleSeriesFamilyMapRepository scheduleSeriesFamilyMapRepository;
    private final ScheduleSeriesRepository scheduleSeriesRepository;
    private final FamilyInfoItemRepository familyInfoItemRepository;

    public BadgeController(
        FamilyAccessGuard familyAccessGuard,
        AuthFacade authFacade,
        UserFamilyLastSeenRepository userFamilyLastSeenRepository,
        RoomRepository roomRepository,
        RoomMemberRepository roomMemberRepository,
        MessageRepository messageRepository,
        PhotoFamilyMapRepository photoFamilyMapRepository,
        PhotoRepository photoRepository,
        ScheduleSeriesFamilyMapRepository scheduleSeriesFamilyMapRepository,
        ScheduleSeriesRepository scheduleSeriesRepository,
        FamilyInfoItemRepository familyInfoItemRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.authFacade = authFacade;
        this.userFamilyLastSeenRepository = userFamilyLastSeenRepository;
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.messageRepository = messageRepository;
        this.photoFamilyMapRepository = photoFamilyMapRepository;
        this.photoRepository = photoRepository;
        this.scheduleSeriesFamilyMapRepository = scheduleSeriesFamilyMapRepository;
        this.scheduleSeriesRepository = scheduleSeriesRepository;
        this.familyInfoItemRepository = familyInfoItemRepository;
    }

    @GetMapping("/families/{familyId}/badges")
    public BadgeResponse badges(@PathVariable UUID familyId) {
        familyAccessGuard.requireFamilyAccess(familyId);

        UUID userId = authFacade.currentUserId();
        UserFamilyLastSeen seen = ensureLastSeen(userId, familyId);

        Optional<OffsetDateTime> latestChat = latestChatUpdate(userId, familyId);
        Optional<OffsetDateTime> latestPhoto = latestPhotoUpdate(familyId);
        Optional<OffsetDateTime> latestCalendar = latestCalendarUpdate(familyId);
        Optional<OffsetDateTime> latestInfo = latestInfoUpdate(familyId);

        return new BadgeResponse(
            isNew(latestChat, seen.getLastSeenChatAt()),
            isNew(latestPhoto, seen.getLastSeenPhotosAt()),
            isNew(latestCalendar, seen.getLastSeenCalendarAt()),
            isNew(latestInfo, seen.getLastSeenInfoAt())
        );
    }

    @PostMapping("/families/{familyId}/seen")
    @Transactional
    public ResponseEntity<Void> seen(
        @PathVariable UUID familyId,
        @Valid @RequestBody SeenRequest request
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        UUID userId = authFacade.currentUserId();
        UserFamilyLastSeen seen = ensureLastSeen(userId, familyId);
        OffsetDateTime now = OffsetDateTime.now();

        switch (request.scope()) {
            case CHAT -> seen.setLastSeenChatAt(now);
            case PHOTOS -> seen.setLastSeenPhotosAt(now);
            case CALENDAR -> seen.setLastSeenCalendarAt(now);
            case INFO -> seen.setLastSeenInfoAt(now);
        }

        seen.touch();
        userFamilyLastSeenRepository.save(seen);
        return ResponseEntity.noContent().build();
    }

    private UserFamilyLastSeen ensureLastSeen(UUID userId, UUID familyId) {
        return userFamilyLastSeenRepository.findByIdUserIdAndIdFamilyId(userId, familyId)
            .orElseGet(() -> {
                UserFamilyLastSeen created = new UserFamilyLastSeen();
                created.setId(new UserFamilyLastSeenId(userId, familyId));
                created.touch();
                try {
                    return userFamilyLastSeenRepository.save(created);
                } catch (DataIntegrityViolationException ex) {
                    return userFamilyLastSeenRepository.findByIdUserIdAndIdFamilyId(userId, familyId)
                        .orElseThrow(() -> ex);
                }
            });
    }

    private Optional<OffsetDateTime> latestChatUpdate(UUID userId, UUID familyId) {
        List<UUID> memberRoomIds = roomMemberRepository.findByIdUserId(userId).stream()
            .map(member -> member.getId().getRoomId())
            .toList();
        if (memberRoomIds.isEmpty()) {
            return Optional.empty();
        }

        List<UUID> familyRoomIds = roomRepository.findByFamilyId(familyId).stream()
            .map(Room::getId)
            .filter(memberRoomIds::contains)
            .toList();
        if (familyRoomIds.isEmpty()) {
            return Optional.empty();
        }

        OffsetDateTime max = null;
        for (UUID roomId : familyRoomIds) {
            Message last = messageRepository.findTopByRoomIdOrderByCreatedAtDesc(roomId).orElse(null);
            if (last != null && (max == null || last.getCreatedAt().isAfter(max))) {
                max = last.getCreatedAt();
            }
        }

        return Optional.ofNullable(max);
    }

    private Optional<OffsetDateTime> latestPhotoUpdate(UUID familyId) {
        List<UUID> photoIds = photoFamilyMapRepository.findByIdFamilyId(familyId).stream()
            .map(map -> map.getId().getPhotoId())
            .toList();
        if (photoIds.isEmpty()) {
            return Optional.empty();
        }

        OffsetDateTime max = photoRepository.findByIdIn(photoIds).stream()
            .map(Photo::getCreatedAt)
            .max(OffsetDateTime::compareTo)
            .orElse(null);

        return Optional.ofNullable(max);
    }

    private Optional<OffsetDateTime> latestCalendarUpdate(UUID familyId) {
        List<UUID> seriesIds = scheduleSeriesFamilyMapRepository.findByIdFamilyId(familyId).stream()
            .map(map -> map.getId().getSeriesId())
            .toList();
        if (seriesIds.isEmpty()) {
            return Optional.empty();
        }

        OffsetDateTime max = scheduleSeriesRepository.findByIdIn(seriesIds).stream()
            .map(ScheduleSeries::getUpdatedAt)
            .max(OffsetDateTime::compareTo)
            .orElse(null);

        return Optional.ofNullable(max);
    }

    private Optional<OffsetDateTime> latestInfoUpdate(UUID familyId) {
        return familyInfoItemRepository.findTopByFamilyIdOrderByUpdatedAtDesc(familyId)
            .map(FamilyInfoItem::getUpdatedAt);
    }

    private boolean isNew(Optional<OffsetDateTime> latest, OffsetDateTime seen) {
        if (latest.isEmpty()) {
            return false;
        }
        if (seen == null) {
            return true;
        }

        return latest.get().isAfter(seen);
    }
}
