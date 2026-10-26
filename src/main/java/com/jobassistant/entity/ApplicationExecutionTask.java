package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity @Table(name="application_execution_tasks") @Getter @Setter @NoArgsConstructor
public class ApplicationExecutionTask {
    @Id @Column(length=64) private String id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="draft_id",nullable=false) private ApplicationDraft draft;
    @Column(nullable=false,length=64) private String payloadHash;
    @Column(nullable=false,length=16) private String action;
    @Column(nullable=false,length=32) private String status;
    @Column(nullable=false) private boolean cancelled;
    @Column(nullable=false) private LocalDateTime createdAt;
    @Column(nullable=false) private LocalDateTime leaseUntil;
}
