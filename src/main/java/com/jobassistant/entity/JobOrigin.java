package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
@Entity @Table(name="job_origins",uniqueConstraints=@UniqueConstraint(columnNames={"source","source_job_id"})) @Getter @Setter @NoArgsConstructor
public class JobOrigin {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @com.fasterxml.jackson.annotation.JsonIgnore @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="job_id",nullable=false) private Job job;
    @Column(nullable=false) private String source;
    @Column(name="source_job_id",nullable=false) private String sourceJobId;
    @Column(length=2048) private String applicationUrl;
    @Column(name="is_active",nullable=false) private boolean available=true;
    @Column(nullable=false) private boolean authoritative;
    @Column(nullable=false) private LocalDateTime firstSeenAt;
    private LocalDateTime lastSeenAt;
}
