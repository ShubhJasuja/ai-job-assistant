package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/** Disclosure audit and browser-reported counts; never an employer submission receipt. */
@Entity @Table(name="browser_autofill_exports") @Getter @Setter
public class BrowserAutofillExport {
    @Id @Column(length=36) private String id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false) private User user;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="resume_id") @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.SET_NULL) private Resume resume;
    @Column(nullable=false) private boolean contactOnly;
    private long profileRevision;private long resumeRevision;
    @Column(nullable=false,length=64) private String payloadHash;
    @Column(nullable=false,length=64) private String destinationHash;
    @Column(nullable=false,length=255) private String destinationHost;
    @Column(nullable=false,length=1200) private String destinationPath;
    @Column(nullable=false) private Instant createdAt;
    @Column(nullable=false) private Instant expiresAt;
    private Instant reportedAt;private Integer reportedFilledFields;private Integer reportedManualFields;
}
