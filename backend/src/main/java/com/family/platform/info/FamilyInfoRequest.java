package com.family.platform.info;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FamilyInfoRequest(
    @NotBlank @Size(max = 140) String title,
    @NotBlank String value,
    boolean pinned,
    int sortOrder
) {
}
