package com.jobassistant.entity;

import jakarta.persistence.*;

/** Separate binary storage keeps document bytes out of resume library queries and responses. */
@Entity @Table(name="resume_original_pdfs")
public class ResumePdfSource {
    @Id @Column(name="resume_id") private Long resumeId;
    @MapsId @OneToOne(fetch=FetchType.LAZY) @JoinColumn(name="resume_id")
    @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE)
    private Resume resume;
    @Column(nullable=false,length=1000000) private byte[] bytes;
}
