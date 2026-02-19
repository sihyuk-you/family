package com.family.platform.photo;

import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.security.AuthFacade;
import com.family.platform.users.AppUserRepository;
import com.family.platform.users.UserRole;
import jakarta.transaction.Transactional;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class PhotoController {

    private final FamilyAccessGuard familyAccessGuard;
    private final AuthFacade authFacade;
    private final PhotoRepository photoRepository;
    private final PhotoFamilyMapRepository photoFamilyMapRepository;
    private final StorageService storageService;
    private final AppUserRepository appUserRepository;

    public PhotoController(
        FamilyAccessGuard familyAccessGuard,
        AuthFacade authFacade,
        PhotoRepository photoRepository,
        PhotoFamilyMapRepository photoFamilyMapRepository,
        StorageService storageService,
        AppUserRepository appUserRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.authFacade = authFacade;
        this.photoRepository = photoRepository;
        this.photoFamilyMapRepository = photoFamilyMapRepository;
        this.storageService = storageService;
        this.appUserRepository = appUserRepository;
    }

    @GetMapping("/families/{familyId}/photos")
    public List<PhotoResponse> listPhotos(
        @PathVariable UUID familyId,
        @RequestParam(required = false) String cursor,
        @RequestParam(defaultValue = "60") int limit
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        OffsetDateTime parsedCursor = null;
        if (cursor != null && !cursor.isBlank()) {
            try {
                parsedCursor = OffsetDateTime.parse(cursor);
            } catch (DateTimeParseException ex) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "커서 형식이 올바르지 않습니다.");
            }
        }
        final OffsetDateTime cursorValue = parsedCursor;

        List<UUID> photoIds = photoFamilyMapRepository.findByIdFamilyId(familyId).stream()
            .map(map -> map.getId().getPhotoId())
            .toList();

        if (photoIds.isEmpty()) {
            return List.of();
        }

        List<Photo> photos = photoRepository.findByIdIn(photoIds).stream()
            .filter(photo -> cursorValue == null || photo.getCreatedAt().isBefore(cursorValue))
            .sorted(Comparator.comparing(Photo::getCreatedAt).reversed())
            .limit(Math.max(1, Math.min(limit, 120)))
            .toList();

        return photos.stream().map(this::toResponse).toList();
    }

    @PostMapping("/photos/upload")
    @Transactional
    public List<PhotoResponse> upload(
        @RequestParam("files") List<MultipartFile> files,
        @RequestParam("targetFamilyIds") List<UUID> targetFamilyIds
    ) {
        if (files == null || files.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "FILES_REQUIRED", "업로드 파일이 필요합니다.");
        }
        if (targetFamilyIds == null || targetFamilyIds.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "FAMILY_REQUIRED", "대상 Family를 선택해주세요.");
        }

        for (UUID familyId : targetFamilyIds) {
            familyAccessGuard.requireFamilyAccess(familyId);
        }

        UUID userId = authFacade.currentUserId();
        List<PhotoResponse> responses = new ArrayList<>();

        for (MultipartFile file : files) {
            StorageService.StoredPhoto stored = storageService.savePhoto(file);

            Photo photo = new Photo();
            photo.setUploaderUserId(userId);
            photo.setOriginalPath(stored.originalStoredName());
            photo.setThumbnailPath(stored.thumbnailStoredName());
            photo.setOriginalName(stored.originalName());
            photo.setContentType(stored.contentType());
            photo.setSizeBytes(stored.size());
            Photo saved = photoRepository.save(photo);

            for (UUID familyId : targetFamilyIds) {
                PhotoFamilyMap map = new PhotoFamilyMap();
                map.setId(new PhotoFamilyMapId(saved.getId(), familyId));
                photoFamilyMapRepository.save(map);
            }

            responses.add(toResponse(saved));
        }

        return responses;
    }

    @DeleteMapping("/photos/{photoId}")
    @Transactional
    public ResponseEntity<Void> deletePhoto(@PathVariable UUID photoId) {
        Photo photo = photoRepository.findById(photoId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "사진을 찾을 수 없습니다."));

        UUID userId = authFacade.currentUserId();
        if (!photo.getUploaderUserId().equals(userId) && authFacade.currentUserRole() != UserRole.ADMIN) {
            throw new AppException(HttpStatus.FORBIDDEN, "PHOTO_DELETE_FORBIDDEN", "삭제 권한이 없습니다.");
        }

        photoFamilyMapRepository.deleteByIdPhotoId(photoId);
        photoRepository.delete(photo);
        storageService.deleteOriginal(photo.getOriginalPath());
        storageService.deleteThumb(photo.getThumbnailPath());

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/families/{familyId}/photos/{photoId}/add")
    @Transactional
    public PhotoResponse addPhotoToFamilyAlbum(
        @PathVariable UUID familyId,
        @PathVariable UUID photoId
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        Photo photo = photoRepository.findById(photoId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "사진을 찾을 수 없습니다."));

        if (!photoFamilyMapRepository.existsByIdPhotoIdAndIdFamilyId(photoId, familyId)) {
            PhotoFamilyMap map = new PhotoFamilyMap();
            map.setId(new PhotoFamilyMapId(photoId, familyId));
            photoFamilyMapRepository.save(map);
        }

        return toResponse(photo);
    }

    @DeleteMapping("/families/{familyId}/photos/{photoId}")
    @Transactional
    public ResponseEntity<Void> removePhotoFromFamily(
        @PathVariable UUID familyId,
        @PathVariable UUID photoId
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);
        if (!photoFamilyMapRepository.existsByIdPhotoIdAndIdFamilyId(photoId, familyId)) {
            throw new AppException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "해당 Family에 사진이 없습니다.");
        }

        photoFamilyMapRepository.deleteByIdPhotoIdAndIdFamilyId(photoId, familyId);
        if (photoFamilyMapRepository.findByIdPhotoId(photoId).isEmpty()) {
            Photo photo = photoRepository.findById(photoId).orElse(null);
            if (photo != null) {
                photoRepository.delete(photo);
                storageService.deleteOriginal(photo.getOriginalPath());
                storageService.deleteThumb(photo.getThumbnailPath());
            }
        }

        return ResponseEntity.noContent().build();
    }

    private PhotoResponse toResponse(Photo photo) {
        List<UUID> families = photoFamilyMapRepository.findByIdPhotoId(photo.getId()).stream()
            .map(map -> map.getId().getFamilyId())
            .toList();

        String uploaderName = appUserRepository.findById(photo.getUploaderUserId())
            .map(user -> user.getNickname() == null || user.getNickname().isBlank() ? user.getName() : user.getNickname())
            .orElse("알 수 없음");

        return new PhotoResponse(
            photo.getId(),
            "/api/v1/public/files/thumb/" + photo.getThumbnailPath(),
            "/api/v1/public/files/original/" + photo.getOriginalPath(),
            resolveMediaType(photo.getContentType()),
            photo.getUploaderUserId(),
            uploaderName,
            photo.getCreatedAt(),
            families
        );
    }

    private String resolveMediaType(String contentType) {
        if (contentType != null && contentType.toLowerCase().startsWith("video/")) {
            return "VIDEO";
        }
        return "PHOTO";
    }
}
