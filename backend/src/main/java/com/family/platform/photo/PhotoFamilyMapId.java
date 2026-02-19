package com.family.platform.photo;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@EqualsAndHashCode
public class PhotoFamilyMapId implements Serializable {

    @Column(name = "photo_id", nullable = false)
    private UUID photoId;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    public PhotoFamilyMapId(UUID photoId, UUID familyId) {
        this.photoId = photoId;
        this.familyId = familyId;
    }
}
