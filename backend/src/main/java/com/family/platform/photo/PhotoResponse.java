package com.family.platform.photo;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record PhotoResponse(
    UUID photoId,
    String thumbnailUrl,
    String originalUrl,
    String mediaType,
    UUID uploaderUserId,
    String uploaderName,
    OffsetDateTime createdAt,
    List<UUID> familyIds
) {
}
