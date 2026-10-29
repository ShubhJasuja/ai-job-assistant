package com.jobassistant.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity @Table(name="application_identities") @Getter @Setter @NoArgsConstructor
public class ApplicationIdentity {
    @Id private Long userId;
    @MapsId @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id")
    @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE)
    private User user;
    @Version private Long revision;
    @Column(nullable=false,length=160) private String fullName;
    @Column(nullable=false) private String email;
    @Column(nullable=false,length=40) private String phone="";
    @Column(nullable=false,columnDefinition="TEXT") private String detailsJson="{}";
    @Column(nullable=false,columnDefinition="TEXT") private String confirmedSkillsJson="[]";
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="default_resume_id")
    @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.SET_NULL)
    private Resume defaultResume;
    @Column(length=64) private String defaultResumeHash;
    private Long defaultResumeRevision;
    @Column(nullable=false) private Instant updatedAt;
    @PrePersist @PreUpdate void timestamp(){updatedAt=Instant.now();}
}
