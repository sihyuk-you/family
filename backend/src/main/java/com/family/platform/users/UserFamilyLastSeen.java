package com.family.platform.users;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_family_last_seen")
@Getter
@Setter
@NoArgsConstructor
public class UserFamilyLastSeen {

    @EmbeddedId
    private UserFamilyLastSeenId id;

    @Column(name = "last_seen_chat_at")
    private OffsetDateTime lastSeenChatAt;

    @Column(name = "last_seen_photos_at")
    private OffsetDateTime lastSeenPhotosAt;

    @Column(name = "last_seen_calendar_at")
    private OffsetDateTime lastSeenCalendarAt;

    @Column(name = "last_seen_info_at")
    private OffsetDateTime lastSeenInfoAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public void touch() {
        this.updatedAt = OffsetDateTime.now();
    }
}
