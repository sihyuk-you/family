package com.family.platform.badge;

import jakarta.validation.constraints.NotNull;

public record SeenRequest(@NotNull SeenScope scope) {
}
