package com.jobassistant.dto;

import com.jobassistant.entity.Job;
import lombok.Data;

import java.util.List;

/**
 * Read-only projection for job responses.
 */
@Data
public class JobResponse {
    private Long id;
    private String title;
    private String company;
    private String location;
    private String remoteStatus;
    private String employmentType;
    private String countryCode;
    private boolean descriptionSnippet;
    private String description;
    private String applicationUrl;
    private String source;
    private String sourceJobId;
    private java.time.LocalDate postedDate;
    private java.time.LocalDateTime sourceUpdatedAt;
    private java.time.LocalDateTime lastSeenAt;
    private java.time.LocalDate deadline;
    private java.time.LocalDateTime ingestedAt;
    private Boolean isActive;
    private java.time.LocalDateTime updatedAt;
    private List<String> skills;
    private String salaryDisplay;
    private java.time.Instant compensationCheckedAt;
    private java.time.Instant publishedAt;
    private java.time.Instant sourceCreatedAt;
    private String publicationBasis;
    private String experienceLevel;
    private java.time.LocalDateTime lastCheckedAt;
    private String applicationCapability;
    private List<Origin> provenance;
    public record Origin(String source,String sourceJobId,String applicationUrl,boolean available,boolean authoritative,java.time.LocalDateTime firstSeenAt,java.time.LocalDateTime lastSeenAt){}

    public static JobResponse from(Job job) {
        JobResponse dto = new JobResponse();
        dto.setId(job.getId());
        dto.setPublishedAt(job.getPublishedAt());
        dto.setSourceCreatedAt(job.getSourceCreatedAt());
        dto.setPublicationBasis(job.getPublicationBasis());
        dto.setCountryCode(job.getCountryCode());dto.setDescriptionSnippet(job.isDescriptionSnippet());
        dto.setProvenance(job.getOrigins().stream().map(o->new Origin(o.getSource(),o.getSourceJobId(),o.getApplicationUrl(),o.isAvailable(),o.isAuthoritative(),o.getFirstSeenAt(),o.getLastSeenAt())).toList());
        dto.setSalaryDisplay(job.getSalaryDisplay());
        dto.setCompensationCheckedAt(job.getCompensationCheckedAt());
        dto.setExperienceLevel(job.getExperienceLevel());
        dto.setLastCheckedAt(job.getLastCheckedAt()!=null?job.getLastCheckedAt():job.getLastSeenAt());
        dto.setApplicationCapability(Boolean.TRUE.equals(job.getIsActive())&&job.getApplicationUrl()!=null&&!job.getApplicationUrl().isBlank()?"EXTERNAL_APPLY":"UNAVAILABLE");
        dto.setTitle(job.getTitle());
        dto.setCompany(job.getCompany());
        dto.setLocation(job.getLocation());
        dto.setRemoteStatus(job.getRemoteStatus() != null ? job.getRemoteStatus().name() : null);
        dto.setEmploymentType(job.getEmploymentType());
        dto.setDescription(com.jobassistant.service.JobText.cleanHtml(job.getDescription()));
        dto.setApplicationUrl(job.getApplicationUrl());
        dto.setSource(job.getSource());
        dto.setSourceJobId(job.getSourceJobId());
        dto.setPostedDate(job.getPostedDate());
        dto.setSourceUpdatedAt(job.getSourceUpdatedAt());
        dto.setLastSeenAt(job.getLastSeenAt());
        dto.setDeadline(job.getDeadline());
        dto.setIngestedAt(job.getIngestedAt());
        dto.setIsActive(job.getIsActive());
        dto.setUpdatedAt(job.getUpdatedAt());
        dto.setSkills(job.getJobSkills().stream()
                .map(skill -> skill.getSkill_name())
                .distinct()
                .toList());
        return dto;
    }
}
