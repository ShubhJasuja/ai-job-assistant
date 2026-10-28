package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity @Table(name="auth_refresh_tokens") @Getter @Setter
public class AuthRefreshToken {
    @Id @Column(length=64) private String tokenHash;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="session_id") private AuthSession session;
    private Instant consumedAt;
}
