package com.jobassistant.service;

import com.jobassistant.dto.ApplicationResponse;
import com.jobassistant.entity.*;
import com.jobassistant.enums.ApplicationStatus;
import com.jobassistant.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

/** Records the candidate's explicit account of an external submission, never an employer receipt. */
@Service
@RequiredArgsConstructor
public class ApplicationReportingService {
    private final CurrentUserService current;
    private final UserRepository users;
    private final ApplicationService applications;
    private final ApplicationRepository records;
    private final ApplicationDraftRepository drafts;
    private final ApplicationEventRepository events;
    private final ApplicationPreparationEventRepository preparationEvents;
    private final JobUserStateRepository discoveryStates;

    @Transactional
    public ApplicationResponse report(Long jobId, boolean confirmed) {
        if (!confirmed) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirm that you submitted this application on the employer site.");
        Long user = current.getCurrentUserId();
        users.findForApplicationCreation(user).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        var draft = drafts.findByUserIdAndJobId(user, jobId).orElse(null);
        if (draft != null) {
            draft = drafts.findOwnedForUpdate(draft.getId(), user).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Preparation not found"));
            if (draft.getActiveTaskId() != null || Set.of("SUBMIT_QUEUED", "SUBMITTING", "UNCERTAIN").contains(draft.getStatus())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "An execution is active or its outcome is uncertain. Resolve it before recording another submission.");
            }
        }
        var existing = records.findByUserIdAndJobId(user, jobId).orElse(null);
        if (draft != null && ("SUBMITTED".equals(draft.getStatus()) || draft.getReceipt() != null)) {
            if (existing != null && existing.getSubmissionReceipt() != null) return ApplicationResponse.from(existing);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An employer receipt is already recorded. Review the existing application.");
        }
        if (existing != null) {
            if (existing.getStatus() == ApplicationStatus.WITHDRAWN) throw new ResponseStatusException(HttpStatus.CONFLICT, "This application was withdrawn. Review its history before recording another submission.");
            if (existing.getSubmissionReceipt() != null || !Set.of(ApplicationStatus.DISCOVERED, ApplicationStatus.SHORTLISTED,
                    ApplicationStatus.REVIEWING, ApplicationStatus.READY_TO_APPLY).contains(existing.getStatus())) {
                return ApplicationResponse.from(existing);
            }
        }
        Application app = existing == null ? applications.create(jobId, user) : existing;
        var before = app.getStatus();
        app.setStatus(ApplicationStatus.APPLIED);
        app.setSubmissionMethod("USER_REPORTED");
        records.save(app);
        events.save(ApplicationEvent.builder().application(app).fromStatus(before).toStatus(ApplicationStatus.APPLIED)
                .notes("Candidate reported submitting on the employer site. No employer receipt was verified.").build());
        discoveryStates.deleteByUserIdAndJobId(user, jobId);
        if (draft != null) {
            draft.setStatus("USER_REPORTED");
            draft.setApproved(false);
            draft.setApprovalExpiresAt(null);
            draft.setApprovalFormHash(null);
            draft.setResultMessage("You reported submitting on the employer site. Pathwise has not verified an employer receipt.");
            drafts.saveAndFlush(draft);
            var event = new ApplicationPreparationEvent();
            event.setDraft(draft); event.setStatus("USER_REPORTED"); event.setPayloadHash(draft.getVersionHash());
            preparationEvents.save(event);
        }
        return ApplicationResponse.from(app);
    }
}
