package com.family.platform.security;

import com.family.platform.common.AppException;
import com.family.platform.users.AppUser;
import com.family.platform.users.AppUserRepository;
import com.family.platform.users.UserRole;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AuthFacade {

    private final AppUserRepository appUserRepository;

    public AuthFacade(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    public AuthenticatedUser currentPrincipal() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (principal instanceof AuthenticatedUser user) {
            return user;
        }
        throw new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "인증이 필요합니다.");
    }

    public UUID currentUserId() {
        return currentPrincipal().userId();
    }

    public UserRole currentUserRole() {
        return currentPrincipal().role();
    }

    public AppUser currentUser() {
        UUID userId = currentUserId();
        return appUserRepository.findById(userId)
            .orElseThrow(() -> new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "사용자를 찾을 수 없습니다."));
    }
}
