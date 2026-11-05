package com.jobassistant.entity;

import com.jobassistant.enums.RemoteStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A normalized job posting, independent of which source it came from.
 *
 * Deduplication: (source, sourceJobId) is unique — the same job cannot be
 * ingested twice from the same source.
 */
@Entity
@Table(name = "jobs", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"source", "source_job_id"})
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false,length=512)
    private String title;

    @Column(nullable = false)
    private String company;

    @Column(nullable = false,length=4000)
    private String location;

    @Enumerated(EnumType.STRING)
    private RemoteStatus remoteStatus;

    @Column(length=50) private String employmentType; // FULL_TIME, PART_TIME, INTERNSHIP, CONTRACT
    @Column(length=2) private String countryCode;
    @Builder.Default @Column(nullable=false) private boolean descriptionSnippet=false;
    @Column(name="canonical_posting_key",length=600) private String canonicalPostingKey;
    @OneToMany(mappedBy="job",cascade=CascadeType.ALL) @BatchSize(size=100) @Builder.Default
    @lombok.ToString.Exclude @lombok.EqualsAndHashCode.Exclude
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<JobOrigin> origins=new ArrayList<>();
    @Column(name="salary_display",length=1000) private String salaryDisplay;
    private java.time.Instant compensationCheckedAt;
    @Transient @lombok.ToString.Exclude private boolean compensationChecked;
    @Column(name="experience_level",length=80) private String experienceLevel;
    @Column(name="last_checked_at") private LocalDateTime lastCheckedAt;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "application_url",length=1024)
    private String applicationUrl;

    /** Source identifier, e.g. "mock", "rss_hackernews". Part of the dedup key. */
    @Column(name = "source", nullable = false,length=100)
    private String source;

    /** The job's own ID within its source. Part of the dedup key. */
    @Column(name = "source_job_id", nullable = false)
    private String sourceJobId;

    @Column(name = "posted_date")
    private LocalDate postedDate;

    /** Precise source publication only; never observation, update or creation time. */
    private java.time.Instant publishedAt;
    private java.time.Instant sourceCreatedAt;
    @Builder.Default @Column(nullable=false,length=20)
    private String publicationBasis = "DATE";

    @Column(name = "source_updated_at")
    private LocalDateTime sourceUpdatedAt;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    @Column(name = "deadline")
    private LocalDate deadline;

    @OneToMany(mappedBy = "job", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    @Builder.Default
    private List<JobSkill> jobSkills = new ArrayList<>();

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private LocalDateTime ingestedAt;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = Boolean.TRUE;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isOpen() {
        return Boolean.TRUE.equals(isActive) && (deadline == null || !deadline.isBefore(LocalDate.now(java.time.ZoneOffset.UTC)));
    }

    @PrePersist
    void prePersist() {
        ingestedAt = LocalDateTime.now();
        isActive = Boolean.TRUE;
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
