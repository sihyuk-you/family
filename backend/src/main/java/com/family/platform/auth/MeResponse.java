package com.family.platform.auth;

import com.family.platform.users.UserRole;
import com.family.platform.users.UserStatus;
import java.util.List;
import java.util.UUID;

public record MeResponse(
    UUID userId,
    String name,
    String phone,
    String nickname,
    UserRole role,
    UserStatus status,
    List<FamilySummary> families
) {
}
