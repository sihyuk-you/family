package com.family.platform.users;

import com.family.platform.common.AppException;
import com.family.platform.common.FamilyAccessGuard;
import com.family.platform.common.PhoneNumberFormatter;
import com.family.platform.family.FamilyRepository;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final FamilyAccessGuard familyAccessGuard;
    private final AppUserRepository appUserRepository;
    private final UserFamilyAccessRepository userFamilyAccessRepository;
    private final UserFamilyColorRepository userFamilyColorRepository;
    private final FamilyRepository familyRepository;

    public AdminUserController(
        FamilyAccessGuard familyAccessGuard,
        AppUserRepository appUserRepository,
        UserFamilyAccessRepository userFamilyAccessRepository,
        UserFamilyColorRepository userFamilyColorRepository,
        FamilyRepository familyRepository
    ) {
        this.familyAccessGuard = familyAccessGuard;
        this.appUserRepository = appUserRepository;
        this.userFamilyAccessRepository = userFamilyAccessRepository;
        this.userFamilyColorRepository = userFamilyColorRepository;
        this.familyRepository = familyRepository;
    }

    @GetMapping
    public List<AdminUserSummary> listUsers(@RequestParam(required = false) UserStatus status) {
        familyAccessGuard.requireAdmin();
        List<AppUser> users = status == null ? appUserRepository.findAll() : appUserRepository.findByStatus(status);

        return users.stream()
            .map(user -> new AdminUserSummary(
                user.getId(),
                user.getName(),
                user.getPhone(),
                user.getNickname(),
                user.getRole(),
                user.getStatus()
            ))
            .toList();
    }

    @PostMapping
    @Transactional
    public AdminUserSummary createUser(@Valid @RequestBody CreateUserRequest request) {
        familyAccessGuard.requireAdmin();

        String name = request.name().trim();
        String phone = PhoneNumberFormatter.normalize(request.phone());
        String nickname = request.nickname().trim();
        String colorHex = request.colorHex().trim().toLowerCase();
        Set<UUID> targetFamilyIds = new HashSet<>(request.familyIds());

        if (phone.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "전화번호 형식이 올바르지 않습니다.");
        }

        if (targetFamilyIds.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "FAMILY_REQUIRED", "사용자를 배정할 Family를 1개 이상 선택하세요.");
        }

        for (UUID familyId : targetFamilyIds) {
            if (!familyRepository.existsById(familyId)) {
                throw new AppException(HttpStatus.NOT_FOUND, "FAMILY_NOT_FOUND", "Family를 찾을 수 없습니다.");
            }
        }

        if (appUserRepository.findByNameAndPhone(name, phone).isPresent()) {
            throw new AppException(HttpStatus.CONFLICT, "USER_DUPLICATED", "동일한 이름/전화번호 사용자 계정이 이미 존재합니다.");
        }

        AppUser user = new AppUser();
        user.setName(name);
        user.setPhone(phone);
        user.setNickname(nickname);
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.APPROVED);

        AppUser saved = appUserRepository.save(user);
        for (UUID familyId : targetFamilyIds) {
            UserFamilyAccess access = new UserFamilyAccess();
            access.setId(new UserFamilyAccessId(saved.getId(), familyId));
            userFamilyAccessRepository.save(access);

            upsertUserFamilyColor(saved.getId(), familyId, colorHex);
        }

        return new AdminUserSummary(
            saved.getId(),
            saved.getName(),
            saved.getPhone(),
            saved.getNickname(),
            saved.getRole(),
            saved.getStatus()
        );
    }

    @PutMapping("/{userId}")
    @Transactional
    public AdminUserSummary updateUser(@PathVariable UUID userId, @Valid @RequestBody CreateUserRequest request) {
        familyAccessGuard.requireAdmin();

        AppUser user = appUserRepository.findById(userId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다."));

        String name = request.name().trim();
        String phone = PhoneNumberFormatter.normalize(request.phone());
        String nickname = request.nickname().trim();
        String colorHex = request.colorHex().trim().toLowerCase();
        Set<UUID> targetFamilyIds = new HashSet<>(request.familyIds());

        if (phone.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "전화번호 형식이 올바르지 않습니다.");
        }

        if (targetFamilyIds.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "FAMILY_REQUIRED", "사용자를 배정할 Family를 1개 이상 선택하세요.");
        }

        for (UUID familyId : targetFamilyIds) {
            if (!familyRepository.existsById(familyId)) {
                throw new AppException(HttpStatus.NOT_FOUND, "FAMILY_NOT_FOUND", "Family를 찾을 수 없습니다.");
            }
        }

        if (appUserRepository.findByNameAndPhoneAndIdNot(name, phone, userId).isPresent()) {
            throw new AppException(HttpStatus.CONFLICT, "USER_DUPLICATED", "동일한 이름/전화번호 사용자 계정이 이미 존재합니다.");
        }

        user.setName(name);
        user.setPhone(phone);
        user.setNickname(nickname);
        AppUser saved = appUserRepository.save(user);

        List<UserFamilyAccess> existing = userFamilyAccessRepository.findByIdUserId(userId);
        Set<UUID> existingIds = existing.stream().map(access -> access.getId().getFamilyId()).collect(java.util.stream.Collectors.toSet());

        for (UUID oldFamilyId : existingIds) {
            if (!targetFamilyIds.contains(oldFamilyId)) {
                userFamilyAccessRepository.deleteByIdUserIdAndIdFamilyId(userId, oldFamilyId);
                userFamilyColorRepository.deleteByIdUserIdAndIdFamilyId(userId, oldFamilyId);
            }
        }

        for (UUID familyId : targetFamilyIds) {
            if (!existingIds.contains(familyId)) {
                UserFamilyAccess access = new UserFamilyAccess();
                access.setId(new UserFamilyAccessId(userId, familyId));
                userFamilyAccessRepository.save(access);
            }
            upsertUserFamilyColor(userId, familyId, colorHex);
        }

        return new AdminUserSummary(
            saved.getId(),
            saved.getName(),
            saved.getPhone(),
            saved.getNickname(),
            saved.getRole(),
            saved.getStatus()
        );
    }

    private void upsertUserFamilyColor(UUID userId, UUID familyId, String colorHex) {
        UserFamilyColor color = userFamilyColorRepository.findByIdUserIdAndIdFamilyId(userId, familyId)
            .orElseGet(() -> {
                UserFamilyColor created = new UserFamilyColor();
                created.setId(new UserFamilyColorId(userId, familyId));
                return created;
            });
        color.setColorHex(colorHex);
        userFamilyColorRepository.save(color);
    }

    @PostMapping("/{userId}/approve")
    @Transactional
    public ResponseEntity<Void> approveUser(@PathVariable UUID userId) {
        familyAccessGuard.requireAdmin();

        AppUser user = appUserRepository.findById(userId)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다."));
        user.setStatus(UserStatus.APPROVED);
        appUserRepository.save(user);

        return ResponseEntity.noContent().build();
    }
}
