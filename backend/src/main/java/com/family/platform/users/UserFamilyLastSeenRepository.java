package com.family.platform.users;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserFamilyLastSeenRepository extends JpaRepository<UserFamilyLastSeen, UserFamilyLastSeenId> {

    Optional<UserFamilyLastSeen> findByIdUserIdAndIdFamilyId(UUID userId, UUID familyId);

    void deleteByIdFamilyId(UUID familyId);
}
