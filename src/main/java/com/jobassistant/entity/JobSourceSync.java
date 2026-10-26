package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name="job_source_syncs") @Data @NoArgsConstructor @AllArgsConstructor
public class JobSourceSync {
    @Id private String source;
    private String status;
    private int consecutiveFailures;
    private Instant lastAttemptAt;
    private Instant lastSuccessAt;
    @Column(name="failure_type") private String failureType;
}
