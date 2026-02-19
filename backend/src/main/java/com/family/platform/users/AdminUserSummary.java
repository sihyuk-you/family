package com.family.platform.users;

import java.util.UUID;

public record AdminUserSummary(
    UUID userId,
    String name,
    String phone,
    String nickname,
    UserRole role,
    UserStatus status
) {
}
