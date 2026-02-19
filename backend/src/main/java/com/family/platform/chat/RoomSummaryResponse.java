package com.family.platform.chat;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RoomSummaryResponse(
    UUID roomId,
    String roomName,
    String lastMessagePreview,
    OffsetDateTime lastMessageAt,
    boolean hasNew
) {
}
