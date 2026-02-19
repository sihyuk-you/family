package com.family.platform.family;

import com.family.platform.chat.MessageRepository;
import com.family.platform.chat.Room;
import com.family.platform.chat.RoomMemberRepository;
import com.family.platform.chat.RoomRepository;
import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.info.FamilyInfoItemRepository;
import com.family.platform.photo.Photo;
import com.family.platform.photo.PhotoFamilyMap;
import com.family.platform.photo.PhotoFamilyMapRepository;
import com.family.platform.photo.PhotoRepository;
import com.family.platform.photo.StorageService;
import com.family.platform.schedule.ScheduleSeries;
import com.family.platform.schedule.ScheduleSeriesFamilyMap;
import com.family.platform.schedule.ScheduleSeriesFamilyMapRepository;
import com.family.platform.schedule.ScheduleSeriesRepository;
import com.family.platform.users.AppUserRepository;
import com.family.platform.users.UserFamilyAccess;
import com.family.platform.users.UserFamilyAccessId;
import com.family.platform.users.UserFamilyAccessRepository;
import com.family.platform.users.UserFamilyColorRepository;
import com.family.platform.users.UserFamilyLastSeenRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminFamilyController {

    private final FamilyAccessGuard familyAccessGuard;
    private final FamilyRepository familyRepository;
    private final UserFamilyAccessRepository userFamilyAccessRepository;
    private final AppUserRepository appUserRepository;
    private final RoomRepository roomRepository;
    private final RoomMemberRepository roomMemberRepository;
    private final MessageRepository messageRepository;
    private final PhotoRepository photoRepository;
    private final PhotoFamilyMapRepository photoFamilyMapRepository;
    private final ScheduleSeriesRepository scheduleSeriesRepository;
    private final ScheduleSeriesFamilyMapRepository scheduleSeriesFamilyMapRepository;
    private final FamilyInfoItemRepository familyInfoItemRepository;
    private final UserFamilyColorRepository userFamilyColorRepository;
    private final UserFamilyLastSeenRepository userFamilyLastSeenRepository;
    private final StorageService storageService;

    public AdminFamilyController(
        FamilyAccessGuard familyAccessGuard,
        FamilyRepository familyRepository,
        UserFamilyAccessRepository userFamilyAccessRepository,
        AppUserRepository appUserRepository,
        RoomRepository roomRepository,
        RoomMemberRepository roomMemberRepository,
        MessageRepository messageRepository,
        PhotoRepository photoRepository,
        PhotoFamilyMapRepository photoFamilyMapRepository,
        ScheduleSeriesRepository scheduleSeriesRepository,
        ScheduleSeriesFamilyMapRepository scheduleSeriesFamilyMapRepository,
        FamilyInfoItemRepository familyInfoItemRepository,
        UserFamilyColorRepository userFamilyColorRepository,
        UserFamilyLastSeenRepository userFamilyLastSeenRepository,
        StorageService storageService
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.familyRepository = familyRepository;
        this.userFamilyAccessRepository = userFamilyAccessRepository;
        this.appUserRepository = appUserRepository;
        this.roomRepository = roomRepository;
        this.roomMemberRepository = roomMemberRepository;
        this.messageRepository = messageRepository;
        this.photoRepository = photoRepository;
        this.photoFamilyMapRepository = photoFamilyMapRepository;
        this.scheduleSeriesRepository = scheduleSeriesRepository;
        this.scheduleSeriesFamilyMapRepository = scheduleSeriesFamilyMapRepository;
        this.familyInfoItemRepository = familyInfoItemRepository;
        this.userFamilyColorRepository = userFamilyColorRepository;
        this.userFamilyLastSeenRepository = userFamilyLastSeenRepository;
        this.storageService = storageService;
    }

    @GetMapping("/families")
    public List<FamilyAdminResponse> listFamilies() {
        familyAccessGuard.requireAdmin();
        return familyRepository.findAll().stream()
            .map(family -> new FamilyAdminResponse(
                family.getId(),
                family.getName(),
                userFamilyAccessRepository.findByIdFamilyId(family.getId()).size()
            ))
            .toList();
    }

    @PostMapping("/families")
    public FamilyAdminResponse createFamily(@Valid @RequestBody CreateFamilyRequest request) {
        familyAccessGuard.requireAdmin();

        String name = request.name().trim();
        if (familyRepository.findByName(name).isPresent()) {
            throw new AppException(HttpStatus.CONFLICT, "FAMILY_NAME_DUPLICATED", "동일한 Family 이름이 이미 존재합니다.");
        }

        Family family = new Family();
        family.setName(name);
        Family saved = familyRepository.save(family);

        return new FamilyAdminResponse(saved.getId(), saved.getName(), 0);
    }

    @DeleteMapping("/families/{familyId}")
    @Transactional
    public ResponseEntity<Void> deleteFamily(@PathVariable UUID familyId) {
        familyAccessGuard.requireAdmin();
        Family family = familyRepository.findById(familyId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "FAMILY_NOT_FOUND", "Family를 찾을 수 없습니다."));

        List<Room> rooms = roomRepository.findByFamilyId(familyId);
        for (Room room : rooms) {
            messageRepository.deleteByRoomId(room.getId());
            roomMemberRepository.deleteByIdRoomId(room.getId());
            roomRepository.delete(room);
        }

        List<PhotoFamilyMap> photoMaps = photoFamilyMapRepository.findByIdFamilyId(familyId);
        Set<UUID> affectedPhotos = new HashSet<>();
        photoMaps.forEach(map -> affectedPhotos.add(map.getId().getPhotoId()));
        photoFamilyMapRepository.deleteByIdFamilyId(familyId);

        for (UUID photoId : affectedPhotos) {
            if (photoFamilyMapRepository.findByIdPhotoId(photoId).isEmpty()) {
                Photo photo = photoRepository.findById(photoId).orElse(null);
                if (photo != null) {
                    storageService.deleteOriginal(photo.getOriginalPath());
                    storageService.deleteThumb(photo.getThumbnailPath());
                    photoRepository.delete(photo);
                }
            }
        }

        List<ScheduleSeriesFamilyMap> scheduleMaps = scheduleSeriesFamilyMapRepository.findByIdFamilyId(familyId);
        Set<UUID> affectedSeries = new HashSet<>();
        scheduleMaps.forEach(map -> affectedSeries.add(map.getId().getSeriesId()));
        scheduleSeriesFamilyMapRepository.deleteByIdFamilyId(familyId);

        for (UUID seriesId : affectedSeries) {
            if (scheduleSeriesFamilyMapRepository.findByIdSeriesId(seriesId).isEmpty()) {
                ScheduleSeries series = scheduleSeriesRepository.findById(seriesId).orElse(null);
                if (series != null) {
                    scheduleSeriesRepository.delete(series);
                }
            }
        }

        familyInfoItemRepository.deleteByFamilyId(familyId);
        userFamilyAccessRepository.deleteByIdFamilyId(familyId);
        userFamilyColorRepository.deleteByIdFamilyId(familyId);
        userFamilyLastSeenRepository.deleteByIdFamilyId(familyId);

        familyRepository.delete(family);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/users/{userId}/families")
    @Transactional
    public ResponseEntity<Void> assignUserFamilies(
        @PathVariable UUID userId,
        @Valid @RequestBody AssignFamiliesRequest request
    ) {
        familyAccessGuard.requireAdmin();

        if (!appUserRepository.existsById(userId)) {
            throw new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다.");
        }

        Set<UUID> targetFamilyIds = new HashSet<>(request.familyIds());
        for (UUID familyId : targetFamilyIds) {
            if (!familyRepository.existsById(familyId)) {
                throw new AppException(HttpStatus.NOT_FOUND, "FAMILY_NOT_FOUND", "Family를 찾을 수 없습니다.");
            }
        }

        List<UserFamilyAccess> existing = userFamilyAccessRepository.findByIdUserId(userId);
        Set<UUID> existingIds = existing.stream().map(access -> access.getId().getFamilyId()).collect(java.util.stream.Collectors.toSet());

        for (UUID oldFamilyId : existingIds) {
            if (!targetFamilyIds.contains(oldFamilyId)) {
                userFamilyAccessRepository.deleteByIdUserIdAndIdFamilyId(userId, oldFamilyId);
            }
        }

        for (UUID familyId : targetFamilyIds) {
            if (!existingIds.contains(familyId)) {
                UserFamilyAccess access = new UserFamilyAccess();
                access.setId(new UserFamilyAccessId(userId, familyId));
                userFamilyAccessRepository.save(access);
            }
        }

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{userId}/families")
    public UserFamiliesResponse getUserFamilies(@PathVariable UUID userId) {
        familyAccessGuard.requireAdmin();

        if (!appUserRepository.existsById(userId)) {
            throw new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다.");
        }

        List<UUID> familyIds = userFamilyAccessRepository.findByIdUserId(userId).stream()
            .map(access -> access.getId().getFamilyId())
            .toList();
        return new UserFamiliesResponse(familyIds);
    }
}
