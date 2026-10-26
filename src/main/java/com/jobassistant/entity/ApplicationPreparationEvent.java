package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity @Table(name="application_preparation_events") @Getter @Setter @NoArgsConstructor
public class ApplicationPreparationEvent {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="draft_id",nullable=false) private ApplicationDraft draft;
    private String status;
    private String payloadHash;
    private String attemptId;
    private LocalDateTime createdAt;
    @PrePersist void created(){createdAt=LocalDateTime.now();}
}
