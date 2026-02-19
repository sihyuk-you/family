package com.family.platform.info;

import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.security.AuthFacade;
import com.family.platform.users.UserFamilyLastSeen;
import com.family.platform.users.UserFamilyLastSeenRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.List;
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
@RequestMapping("/api/v1")
public class FamilyInfoController {

    private final FamilyAccessGuard familyAccessGuard;
    private final AuthFacade authFacade;
    private final FamilyInfoItemRepository familyInfoItemRepository;
    private final UserFamilyLastSeenRepository userFamilyLastSeenRepository;

    public FamilyInfoController(
        FamilyAccessGuard familyAccessGuard,
        AuthFacade authFacade,
        FamilyInfoItemRepository familyInfoItemRepository,
        UserFamilyLastSeenRepository userFamilyLastSeenRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.authFacade = authFacade;
        this.familyInfoItemRepository = familyInfoItemRepository;
        this.userFamilyLastSeenRepository = userFamilyLastSeenRepository;
    }

    @GetMapping("/families/{familyId}/info")
    public List<FamilyInfoResponse> list(@PathVariable UUID familyId) {
        familyAccessGuard.requireFamilyAccess(familyId);

        OffsetDateTime seenAt = userFamilyLastSeenRepository.findByIdUserIdAndIdFamilyId(authFacade.currentUserId(), familyId)
            .map(UserFamilyLastSeen::getLastSeenInfoAt)
            .orElse(null);

        return familyInfoItemRepository.findByFamilyIdOrderByPinnedDescSortOrderAscUpdatedAtDesc(familyId).stream()
            .map(item -> new FamilyInfoResponse(
                item.getId(),
                item.getTitle(),
                item.getItemValue(),
                item.isPinned(),
                item.getSortOrder(),
                item.getUpdatedBy(),
                item.getUpdatedAt(),
                seenAt != null && item.getUpdatedAt().isAfter(seenAt)
            ))
            .toList();
    }

    @PostMapping("/families/{familyId}/info")
    @Transactional
    public FamilyInfoResponse create(
        @PathVariable UUID familyId,
        @Valid @RequestBody FamilyInfoRequest request
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        FamilyInfoItem item = new FamilyInfoItem();
        item.setFamilyId(familyId);
        item.setTitle(request.title().trim());
        item.setItemValue(request.value().trim());
        item.setPinned(request.pinned());
        item.setSortOrder(request.sortOrder());
        item.setUpdatedBy(authFacade.currentUserId());

        FamilyInfoItem saved = familyInfoItemRepository.save(item);
        return toResponse(saved, false);
    }

    @PutMapping("/families/{familyId}/info/{itemId}")
    @Transactional
    public FamilyInfoResponse update(
        @PathVariable UUID familyId,
        @PathVariable UUID itemId,
        @Valid @RequestBody FamilyInfoRequest request
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);
        FamilyInfoItem item = findItem(itemId, familyId);

        item.setTitle(request.title().trim());
        item.setItemValue(request.value().trim());
        item.setPinned(request.pinned());
        item.setSortOrder(request.sortOrder());
        item.setUpdatedBy(authFacade.currentUserId());

        FamilyInfoItem saved = familyInfoItemRepository.save(item);
        return toResponse(saved, false);
    }

    @DeleteMapping("/families/{familyId}/info/{itemId}")
    @Transactional
    public ResponseEntity<Void> delete(
        @PathVariable UUID familyId,
        @PathVariable UUID itemId
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);
        FamilyInfoItem item = findItem(itemId, familyId);
        familyInfoItemRepository.delete(item);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/families/{familyId}/info/{itemId}/pin")
    @Transactional
    public FamilyInfoResponse pin(
        @PathVariable UUID familyId,
        @PathVariable UUID itemId,
        @RequestBody PinRequest request
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);
        FamilyInfoItem item = findItem(itemId, familyId);

        item.setPinned(request.pinned());
        item.setUpdatedBy(authFacade.currentUserId());

        FamilyInfoItem saved = familyInfoItemRepository.save(item);
        return toResponse(saved, false);
    }

    private FamilyInfoItem findItem(UUID itemId, UUID familyId) {
        FamilyInfoItem item = familyInfoItemRepository.findById(itemId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "INFO_NOT_FOUND", "가족정보 항목을 찾을 수 없습니다."));
        if (!item.getFamilyId().equals(familyId)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_FAMILY", "Family가 일치하지 않습니다.");
        }
        return item;
    }

    private FamilyInfoResponse toResponse(FamilyInfoItem item, boolean hasNew) {
        return new FamilyInfoResponse(
            item.getId(),
            item.getTitle(),
            item.getItemValue(),
            item.isPinned(),
            item.getSortOrder(),
            item.getUpdatedBy(),
            item.getUpdatedAt(),
            hasNew
        );
    }
}
