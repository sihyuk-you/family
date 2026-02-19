package com.family.platform.users;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_family_color")
@Getter
@Setter
@NoArgsConstructor
public class UserFamilyColor {

    @EmbeddedId
    private UserFamilyColorId id;

    @Column(name = "color_hex", nullable = false, length = 7)
    private String colorHex;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    @PreUpdate
    public void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
