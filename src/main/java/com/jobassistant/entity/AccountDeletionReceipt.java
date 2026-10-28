package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.Instant;

@Entity @Table(name="account_deletion_receipts") @Getter @Setter
public class AccountDeletionReceipt {
    @Id @Column(length=36) private String id;
    @Column(nullable=false) private Long formerUserId;
    @Column(nullable=false) private Instant deletedAt;
}
