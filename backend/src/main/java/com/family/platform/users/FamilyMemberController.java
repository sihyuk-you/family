package com.family.platform.users;

import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class FamilyMemberController {

    private final FamilyAccessGuard familyAccessGuard;
    private final UserFamilyAccessRepository userFamilyAccessRepository;
    private final AppUserRepository appUserRepository;
    private final UserFamilyColorRepository userFamilyColorRepository;

    public FamilyMemberController(
        FamilyAccessGuard familyAccessGuard,
        UserFamilyAccessRepository userFamilyAccessRepository,
        AppUserRepository appUserRepository,
        UserFamilyColorRepository userFamilyColorRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.userFamilyAccessRepository = userFamilyAccessRepository;
        this.appUserRepository = appUserRepository;
        this.userFamilyColorRepository = userFamilyColorRepository;
    }

    @GetMapping("/families/{familyId}/members")
    public List<MemberSummaryResponse> list(@PathVariable UUID familyId) {
        familyAccessGuard.requireFamilyAccess(familyId);

        return userFamilyAccessRepository.findByIdFamilyId(familyId).stream()
            .map(access -> appUserRepository.findById(access.getId().getUserId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다.")))
            .map(user -> new MemberSummaryResponse(
                user.getId(),
                user.getName(),
                user.getNickname(),
                user.getRole(),
                userFamilyColorRepository.findByIdUserIdAndIdFamilyId(user.getId(), familyId)
                    .map(UserFamilyColor::getColorHex)
                    .orElse("#3b82f6")
            ))
            .toList();
    }

    @PutMapping("/families/{familyId}/members/{userId}/color")
    @Transactional
    public ResponseEntity<Void> updateColor(
        @PathVariable UUID familyId,
        @PathVariable UUID userId,
        @Valid @RequestBody MemberColorRequest request
    ) {
        familyAccessGuard.requireFamilyAccess(familyId);

        if (!userFamilyAccessRepository.existsByIdUserIdAndIdFamilyId(userId, familyId)) {
            throw new AppException(HttpStatus.NOT_FOUND, "USER_NOT_IN_FAMILY", "Family 멤버를 찾을 수 없습니다.");
        }

        UserFamilyColor color = userFamilyColorRepository.findByIdUserIdAndIdFamilyId(userId, familyId)
            .orElseGet(() -> {
                UserFamilyColor created = new UserFamilyColor();
                created.setId(new UserFamilyColorId(userId, familyId));
                return created;
            });
        color.setColorHex(request.colorHex());
        userFamilyColorRepository.save(color);

        return ResponseEntity.noContent().build();
    }
}
