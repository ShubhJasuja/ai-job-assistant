package com.jobassistant.dto;

import com.jobassistant.entity.Job;
import com.jobassistant.entity.JobMatch;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class JobDiscoveryResponse {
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
    private LocalDate postedDate;
    private LocalDateTime sourceUpdatedAt;
    private LocalDateTime ingestedAt;
    private LocalDateTime lastSeenAt;
    private Boolean isActive;
    private List<String> skills;
    private Integer matchScore;
    private String explanation;
    private List<String> matchedSkills;
    private List<String> missingSkills;
    private String userState;
    private String salaryDisplay;
    private java.time.Instant compensationCheckedAt;
    private java.time.Instant publishedAt;
    private java.time.Instant sourceCreatedAt;
    private String publicationBasis;
    private String experienceLevel;
    private LocalDateTime lastCheckedAt;
    private String applicationCapability;
    private List<JobResponse.Origin> provenance;

    public static JobDiscoveryResponse from(Job job, JobMatch match, String userState) {
        JobDiscoveryResponse response = new JobDiscoveryResponse();
        response.setId(job.getId());
        response.setPublishedAt(job.getPublishedAt());
        response.setSourceCreatedAt(job.getSourceCreatedAt());
        response.setPublicationBasis(job.getPublicationBasis());
        response.setCountryCode(job.getCountryCode());response.setDescriptionSnippet(job.isDescriptionSnippet());
        var metadata=JobResponse.from(job);
        response.setProvenance(metadata.getProvenance());
        response.setSalaryDisplay(metadata.getSalaryDisplay());response.setExperienceLevel(metadata.getExperienceLevel());
        response.setCompensationCheckedAt(metadata.getCompensationCheckedAt());
        response.setLastCheckedAt(metadata.getLastCheckedAt());response.setApplicationCapability(metadata.getApplicationCapability());
        response.setTitle(job.getTitle());
        response.setCompany(job.getCompany());
        response.setLocation(job.getLocation());
        response.setRemoteStatus(job.getRemoteStatus() != null ? job.getRemoteStatus().name() : null);
        response.setEmploymentType(job.getEmploymentType());
        response.setDescription(com.jobassistant.service.JobText.cleanHtml(job.getDescription()));
        response.setApplicationUrl(job.getApplicationUrl());
        response.setSource(job.getSource());
        response.setPostedDate(job.getPostedDate());
        response.setSourceUpdatedAt(job.getSourceUpdatedAt());
        response.setIngestedAt(job.getIngestedAt());
        response.setLastSeenAt(job.getLastSeenAt());
        response.setIsActive(job.getIsActive());
        response.setSkills(job.getJobSkills().stream().map(skill -> skill.getSkill_name()).distinct().toList());
        response.setMatchScore(match != null ? match.getScore() : null);
        response.setExplanation(match != null ? match.getExplanation() : null);
        response.setMatchedSkills(match != null ? splitSkills(match.getMatchedSkills()) : List.of());
        response.setMissingSkills(match != null ? splitSkills(match.getMissingSkills()) : List.of());
        response.setUserState(userState);
        return response;
    }

    private static List<String> splitSkills(String skills) {
        if (skills == null || skills.isBlank()) return List.of();
        return java.util.Arrays.stream(skills.split(","))
                .map(String::trim)
                .filter(skill -> !skill.isEmpty())
                .distinct()
                .toList();
    }
}
