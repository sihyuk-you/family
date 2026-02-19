package com.family.platform.chat;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    List<Room> findByFamilyId(UUID familyId);

    void deleteByFamilyId(UUID familyId);
}
