package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
@Entity @Table(name="product_feedback") @Getter @Setter
public class ProductFeedback {
    @Id @Column(length=36) private String id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false) @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE) private User user;
    @Column(nullable=false,length=20) private String category;
    @Column(nullable=false,length=2000) private String message;
    @Column(nullable=false) private Instant createdAt;
}
