package com.family.platform.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameRoomRequest(
    @NotBlank(message = "방 제목을 입력해주세요.")
    @Size(max = 140, message = "방 제목은 140자 이하여야 합니다.")
    String roomName
) {
}
