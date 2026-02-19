package com.family.platform.chat;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.UUID;

public record AddRoomMembersRequest(
    @NotEmpty(message = "추가할 가족을 선택해주세요.")
    List<UUID> memberUserIds
) {
}
