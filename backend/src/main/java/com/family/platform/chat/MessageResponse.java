package com.family.platform.chat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record MessageResponse(
    Long id,
    UUID senderUserId,
    String senderName,
    MessageType type,
    String text,
    UUID attachmentPhotoId,
    String photoThumbnailUrl,
    String photoOriginalUrl,
    boolean photoInAlbum,
    BigDecimal locationLat,
    BigDecimal locationLng,
    OffsetDateTime createdAt
) {
}
