package com.family.platform.info;

import java.time.OffsetDateTime;
import java.util.UUID;

public record FamilyInfoResponse(
    UUID itemId,
    String title,
    String value,
    boolean pinned,
    int sortOrder,
    UUID updatedBy,
    OffsetDateTime updatedAt,
    boolean hasNew
) {
}
