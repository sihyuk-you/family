package com.family.platform.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    @NotBlank @Size(max = 100) String name,
    @NotBlank @Size(max = 30) String phone
) {
}
