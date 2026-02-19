package com.family.platform.users;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserFamilyAccessRepository extends JpaRepository<UserFamilyAccess, UserFamilyAccessId> {

    List<UserFamilyAccess> findByIdUserId(UUID userId);

    List<UserFamilyAccess> findByIdFamilyId(UUID familyId);

    boolean existsByIdUserIdAndIdFamilyId(UUID userId, UUID familyId);

    void deleteByIdUserIdAndIdFamilyId(UUID userId, UUID familyId);

    void deleteByIdUserId(UUID userId);

    void deleteByIdFamilyId(UUID familyId);
}
