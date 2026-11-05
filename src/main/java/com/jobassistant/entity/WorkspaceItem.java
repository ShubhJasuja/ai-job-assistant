package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity @Table(name="workspace_items") @Getter @Setter @NoArgsConstructor
@org.hibernate.annotations.SQLRestriction("deleted_at IS NULL")
public class WorkspaceItem {
    public enum Kind { RESUME_VERSION, COVER_LETTER, INTERVIEW, SAVED_SEARCH, REMINDER }
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id", nullable=false) private User user;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=32) private Kind kind;
    @Column(nullable=false) private String title;
    @Column(nullable=false, columnDefinition="TEXT") private String content;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="job_id") private Job job;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="resume_id") private Resume resume;
    private LocalDate dueDate;
    @Column(nullable=false) private boolean reviewed;
    @Column(nullable=false) private LocalDateTime createdAt;
    @Column(nullable=false) private LocalDateTime updatedAt;
    @Column(columnDefinition="TEXT") private String originalContent;
    @Column(columnDefinition="TEXT") private String jobDescription;
    @Column(columnDefinition="TEXT") private String originalLatexSource;
    @Column(columnDefinition="TEXT") private String originalDesignSource;
    @Column(columnDefinition="TEXT") private String latexSource;
    @Column(length=64) private String generationKey;
    @Version private Long revision = 0L;
    private LocalDateTime deletedAt;
    @PrePersist void create() { createdAt=LocalDateTime.now(); updatedAt=createdAt; }
    @PreUpdate void update() { updatedAt=LocalDateTime.now(); }
}
