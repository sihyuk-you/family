package com.family.platform.users;

import java.util.UUID;

public record MemberSummaryResponse(
    UUID userId,
    String name,
    String nickname,
    UserRole role,
    String colorHex
) {
}
