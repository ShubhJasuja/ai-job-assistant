package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity @Table(name="outbound_emails") @Getter @Setter
public class OutboundEmail {
    @Id @Column(length=36) private String id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="user_id") private User user;
    @Column(nullable=false,length=200) private String subject;
    @Column(columnDefinition="text") private String encryptedBody;
    @Column(nullable=false,unique=true,length=128) private String deduplicationKey;
    @Column(nullable=false) private Instant createdAt;
    @Column(nullable=false) private Instant expiresAt;
    @Column(nullable=false) private Instant nextAttemptAt;
    private Instant sentAt;
    @Column(nullable=false) private int attempts;
    @Column(nullable=false,length=16) private String state;
}
