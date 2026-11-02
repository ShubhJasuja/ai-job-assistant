package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
@Entity @Table(name="product_insight_preferences") @Getter @Setter
public class ProductInsightPreference {
    @Id private Long userId;
    @MapsId @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id") @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE) private User user;
    private boolean enabled;
    private Instant updatedAt=Instant.now();
}
