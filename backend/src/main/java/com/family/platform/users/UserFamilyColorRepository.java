package com.family.platform.users;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UserFamilyColorRepository extends JpaRepository<UserFamilyColor, UserFamilyColorId> {

    Optional<UserFamilyColor> findByIdUserIdAndIdFamilyId(UUID userId, UUID familyId);
    void deleteByIdUserIdAndIdFamilyId(UUID userId, UUID familyId);

    void deleteByIdFamilyId(UUID familyId);

    List<UserFamilyColor> findByIdFamilyId(UUID familyId);
}
