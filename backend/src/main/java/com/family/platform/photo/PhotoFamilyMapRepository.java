package com.family.platform.photo;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoFamilyMapRepository extends JpaRepository<PhotoFamilyMap, PhotoFamilyMapId> {

    List<PhotoFamilyMap> findByIdFamilyId(UUID familyId);

    List<PhotoFamilyMap> findByIdPhotoId(UUID photoId);

    List<PhotoFamilyMap> findByIdFamilyIdAndIdPhotoIdIn(UUID familyId, Set<UUID> photoIds);

    boolean existsByIdPhotoIdAndIdFamilyId(UUID photoId, UUID familyId);

    void deleteByIdPhotoId(UUID photoId);

    void deleteByIdPhotoIdAndIdFamilyId(UUID photoId, UUID familyId);

    void deleteByIdFamilyId(UUID familyId);
}
