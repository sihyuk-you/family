package com.family.platform.photo;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoRepository extends JpaRepository<Photo, UUID> {

    List<Photo> findTop100ByCreatedAtBeforeOrderByCreatedAtDescIdDesc(OffsetDateTime cursor);

    List<Photo> findTop100ByOrderByCreatedAtDescIdDesc();

    Optional<Photo> findTopByOrderByCreatedAtDesc();

    List<Photo> findByIdIn(Collection<UUID> ids);
}
