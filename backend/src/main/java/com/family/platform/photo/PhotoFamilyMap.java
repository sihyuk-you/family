package com.family.platform.photo;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "photo_family_map")
@Getter
@Setter
@NoArgsConstructor
public class PhotoFamilyMap {

    @EmbeddedId
    private PhotoFamilyMapId id;
}
