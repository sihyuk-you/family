package com.family.platform.chat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, Long> {

    List<Message> findTop50ByRoomIdOrderByIdDesc(UUID roomId);

    List<Message> findByRoomIdAndIdGreaterThanOrderByIdAsc(UUID roomId, Long afterId);

    Optional<Message> findTopByRoomIdOrderByIdDesc(UUID roomId);

    Optional<Message> findTopByRoomIdOrderByCreatedAtDesc(UUID roomId);

    void deleteByRoomId(UUID roomId);
}
