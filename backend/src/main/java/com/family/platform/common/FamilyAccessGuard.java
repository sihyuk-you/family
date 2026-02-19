package com.family.platform.common;

import com.family.platform.family.Family;
import com.family.platform.family.FamilyRepository;
import com.family.platform.security.AuthFacade;
import com.family.platform.users.UserRole;
import com.family.platform.users.UserFamilyAccessRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class FamilyAccessGuard {

    private final UserFamilyAccessRepository userFamilyAccessRepository;
    private final FamilyRepository familyRepository;
    private final AuthFacade authFacade;

    public FamilyAccessGuard(
        UserFamilyAccessRepository userFamilyAccessRepository,
        FamilyRepository familyRepository,
        AuthFacade authFacade
    ) {
        this.userFamilyAccessRepository = userFamilyAccessRepository;
        this.familyRepository = familyRepository;
        this.authFacade = authFacade;
    }

    public Family requireFamily(UUID familyId) {
        return familyRepository.findById(familyId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "FAMILY_NOT_FOUND", "Family를 찾을 수 없습니다."));
    }

    public void requireFamilyAccess(UUID familyId) {
        requireFamily(familyId);

        if (authFacade.currentUserRole() == UserRole.ADMIN) {
            return;
        }

        boolean hasAccess = userFamilyAccessRepository.existsByIdUserIdAndIdFamilyId(authFacade.currentUserId(), familyId);
        if (!hasAccess) {
            throw new AppException(HttpStatus.FORBIDDEN, "NO_FAMILY_ACCESS", "해당 Family 접근 권한이 없습니다.");
        }
    }

    public void requireAdmin() {
        if (authFacade.currentUserRole() != UserRole.ADMIN) {
            throw new AppException(HttpStatus.FORBIDDEN, "ADMIN_ONLY", "관리자 권한이 필요합니다.");
        }
    }
}
