package com.family.platform.chat;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

public record SendMessageRequest(
    @NotNull MessageType type,
    String text,
    UUID attachmentPhotoId,
    BigDecimal locationLat,
    BigDecimal locationLng
) {
}
