package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a user's resume (base + versions).
 * Keeps the first implementation simple but extensible.
 */
@Entity
@Table(name = "resumes")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Resume {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version @Builder.Default private Long revision = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String content;

    @Builder.Default @Column(nullable=false, length=16) private String format = "TEXT";
    @Column(columnDefinition="TEXT") private String latexSource;
    @Column(columnDefinition="TEXT") private String designSource;
    // Binary source is deliberately read through OriginalResumePdf, never on library/list queries.
    @Column(length=64) private String originalPdfContentHash;
    @Column(length=64) private String originalPdfSha256;
    private Integer originalPdfPages;

    private Boolean isBase; // true = base resume, false = tailored version

    @OneToMany(mappedBy = "baseResume", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Resume> versions = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "base_resume_id")
    private Resume baseResume;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
