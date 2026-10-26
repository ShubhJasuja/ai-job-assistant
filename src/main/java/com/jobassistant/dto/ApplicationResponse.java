package com.jobassistant.dto;

import com.jobassistant.entity.Application;
import com.jobassistant.enums.ApplicationStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApplicationResponse {
    private Long id;
    private Long jobId;
    private String jobTitle;
    private String company;
    private String location;
    private String applicationUrl;
    private ApplicationStatus status;
    private String notes;
    private java.time.LocalDate followUpDate;
    private String recruiter;
    private String tags;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String submissionMethod;
    private String submissionReceipt;
    private boolean submissionConfirmed;

    public static ApplicationResponse from(Application application) {
        ApplicationResponse response = new ApplicationResponse();
        response.setId(application.getId());
        response.setSubmissionMethod(application.getSubmissionMethod()==null?"MANUAL_TRACKING":application.getSubmissionMethod());
        response.setSubmissionReceipt(application.getSubmissionReceipt());
        response.setSubmissionConfirmed(application.getSubmissionReceipt()!=null);
        response.setJobId(application.getJob().getId());
        response.setJobTitle(application.getJob().getTitle());
        response.setCompany(application.getJob().getCompany());
        response.setLocation(application.getJob().getLocation());
        response.setApplicationUrl(application.getJob().getApplicationUrl());
        response.setStatus(application.getStatus());
        response.setNotes(application.getNotes());
        response.setFollowUpDate(application.getFollowUpDate());
        response.setRecruiter(application.getRecruiter());
        response.setTags(application.getTags());
        response.setCreatedAt(application.getCreatedAt());
        response.setUpdatedAt(application.getUpdatedAt());
        return response;
    }
}
