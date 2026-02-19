package com.family.platform.users;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CreateUserRequest(
    @NotBlank @Size(max = 100) String name,
    @NotBlank @Size(max = 30) String phone,
    @NotBlank @Size(max = 100) String nickname,
    @NotBlank @Pattern(regexp = "^#[0-9a-fA-F]{6}$") String colorHex,
    @NotNull @Size(min = 1) List<UUID> familyIds
) {
}
