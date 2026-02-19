package com.family.platform.family;

import java.util.List;
import java.util.UUID;

public record UserFamiliesResponse(
    List<UUID> familyIds
) {
}
