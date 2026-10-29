package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name="notification_preferences") @Getter @Setter
public class NotificationPreference {
    @Id private Long userId;
    @MapsId @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id") private User user;
    private String frequency="OFF";
    private boolean reminders;
    private String timeZone="UTC";
    private Instant enabledAt;
    private long initialJobId;
    private long lastSearchId;
    private String lastError;
    private Instant nextRunAt=Instant.now();
    private Instant nextSearchAt=Instant.now();
}
