package com.family.platform.chat;

import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CreateRoomRequest(
    @Size(max = 140) String roomName,
    List<UUID> memberUserIds
) {
}
