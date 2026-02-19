package com.family.platform.family;

import java.util.UUID;

public record FamilyAdminResponse(UUID familyId, String name, int memberCount) {
}
