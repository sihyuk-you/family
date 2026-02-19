package com.family.platform.chat;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomMemberRepository extends JpaRepository<RoomMember, RoomMemberId> {

    List<RoomMember> findByIdRoomId(UUID roomId);

    List<RoomMember> findByIdUserId(UUID userId);

    boolean existsByIdRoomIdAndIdUserId(UUID roomId, UUID userId);

    void deleteByIdRoomId(UUID roomId);
}
