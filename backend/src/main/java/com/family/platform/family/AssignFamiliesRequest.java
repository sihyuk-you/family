package com.family.platform.family;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record AssignFamiliesRequest(
    @NotNull List<UUID> familyIds
) {
}
