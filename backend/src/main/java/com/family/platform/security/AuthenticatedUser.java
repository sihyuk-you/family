package com.family.platform.security;

import com.family.platform.users.UserRole;
import java.util.UUID;

public record AuthenticatedUser(UUID userId, UserRole role) {
}
