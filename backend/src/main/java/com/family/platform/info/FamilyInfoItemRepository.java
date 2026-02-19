package com.family.platform.info;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FamilyInfoItemRepository extends JpaRepository<FamilyInfoItem, UUID> {

    List<FamilyInfoItem> findByFamilyIdOrderByPinnedDescSortOrderAscUpdatedAtDesc(UUID familyId);

    Optional<FamilyInfoItem> findTopByFamilyIdOrderByUpdatedAtDesc(UUID familyId);

    List<FamilyInfoItem> findByFamilyIdAndUpdatedAtAfter(UUID familyId, OffsetDateTime threshold);

    void deleteByFamilyId(UUID familyId);
}
