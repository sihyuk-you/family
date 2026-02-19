package com.family.platform.users;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record MemberColorRequest(
    @NotBlank @Pattern(regexp = "^#[0-9a-fA-F]{6}$") String colorHex
) {
}
