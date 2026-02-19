package com.family.platform.auth;

import com.family.platform.common.AppException;
import com.family.platform.common.PhoneNumberFormatter;
import com.family.platform.config.JwtProperties;
import com.family.platform.family.FamilyRepository;
import com.family.platform.security.AuthFacade;
import com.family.platform.security.JwtTokenService;
import com.family.platform.users.AppUser;
import com.family.platform.users.AppUserRepository;
import com.family.platform.users.UserFamilyAccessRepository;
import com.family.platform.users.UserStatus;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AppUserRepository appUserRepository;
    private final JwtTokenService jwtTokenService;
    private final JwtProperties jwtProperties;
    private final AuthFacade authFacade;
    private final UserFamilyAccessRepository userFamilyAccessRepository;
    private final FamilyRepository familyRepository;

    public AuthController(
        AppUserRepository appUserRepository,
        JwtTokenService jwtTokenService,
        JwtProperties jwtProperties,
        AuthFacade authFacade,
        UserFamilyAccessRepository userFamilyAccessRepository,
        FamilyRepository familyRepository
    ) {
        this.appUserRepository = appUserRepository;
        this.jwtTokenService = jwtTokenService;
        this.jwtProperties = jwtProperties;
        this.authFacade = authFacade;
        this.userFamilyAccessRepository = userFamilyAccessRepository;
        this.familyRepository = familyRepository;
    }

    @PostMapping("/auth/login")
    public ResponseEntity<LoginResponse> login(
        @Valid @RequestBody LoginRequest request,
        HttpServletResponse response
    ) {
        String phone = PhoneNumberFormatter.normalize(request.phone());
        if (phone.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "전화번호 형식이 올바르지 않습니다.");
        }

        AppUser user = appUserRepository.findByNameAndPhone(request.name().trim(), phone)
            .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "등록된 사용자가 아닙니다. 관리자에게 계정 생성을 요청하세요."));

        if (user.getStatus() != UserStatus.APPROVED) {
            user.setStatus(UserStatus.APPROVED);
            appUserRepository.save(user);
        }

        issueCookie(user, response);

        return ResponseEntity.ok(new LoginResponse(true, "로그인되었습니다."));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Void> logout(HttpServletResponse response) {
        Cookie cookie = new Cookie(jwtProperties.cookieName(), "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        response.addCookie(cookie);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public MeResponse me() {
        AppUser user = authFacade.currentUser();
        List<FamilySummary> families = userFamilyAccessRepository.findByIdUserId(user.getId()).stream()
            .map(access -> familyRepository.findById(access.getId().getFamilyId())
                .orElseThrow(() -> new AppException(HttpStatus.NOT_FOUND, "FAMILY_NOT_FOUND", "Family를 찾을 수 없습니다.")))
            .map(family -> new FamilySummary(family.getId(), family.getName()))
            .toList();

        return new MeResponse(
            user.getId(),
            user.getName(),
            user.getPhone(),
            user.getNickname(),
            user.getRole(),
            user.getStatus(),
            families
        );
    }

    private void issueCookie(AppUser user, HttpServletResponse response) {
        String token = jwtTokenService.issueToken(user.getId(), user.getRole());
        Cookie cookie = new Cookie(jwtProperties.cookieName(), token);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge((int) (jwtProperties.expirationDays() * 24 * 60 * 60));
        response.addCookie(cookie);
    }
}
