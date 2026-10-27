package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.enums.ApplicationStatus;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApplicationReportingServiceTest {
    private final CurrentUserService current = mock(CurrentUserService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationService applications = mock(ApplicationService.class);
    private final ApplicationRepository records = mock(ApplicationRepository.class);
    private final ApplicationDraftRepository drafts = mock(ApplicationDraftRepository.class);
    private final ApplicationEventRepository events = mock(ApplicationEventRepository.class);
    private final ApplicationPreparationEventRepository preparationEvents = mock(ApplicationPreparationEventRepository.class);
    private final JobUserStateRepository states = mock(JobUserStateRepository.class);
    private final ApplicationReportingService service = new ApplicationReportingService(current, users, applications, records, drafts, events, preparationEvents, states);
    private final User user = User.builder().id(7L).build();
    private final Job job = Job.builder().id(10L).title("Engineer").build();

    private void account() {
        when(current.getCurrentUserId()).thenReturn(7L);
        when(users.findForApplicationCreation(7L)).thenReturn(Optional.of(user));
    }
    private Application app(ApplicationStatus stage) { return Application.builder().id(3L).user(user).job(job).status(stage).notes("Keep my notes").build(); }
    private ApplicationDraft draft(String status) {
        var draft = ApplicationDraft.builder().id(5L).job(job).user(user).status(status).approved(true).snapshotJson("unchanged-private-snapshot").build();
        when(drafts.findByUserIdAndJobId(7L, 10L)).thenReturn(Optional.of(draft));
        when(drafts.findOwnedForUpdate(5L, 7L)).thenReturn(Optional.of(draft));
        return draft;
    }
    @Test void requiresExplicitConfirmationBeforeAnyReads() {
        assertThatThrownBy(() -> service.report(10L, false)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(current, users, applications, records, drafts, events);
    }
    @Test void createsOnlyForAuthenticatedAccountAndNeverInventsReceipt() {
        account(); var app = app(ApplicationStatus.DISCOVERED);
        when(applications.create(10L, 7L)).thenReturn(app);
        var response = service.report(10L, true);
        assertThat(response.getStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(response.getSubmissionMethod()).isEqualTo("USER_REPORTED");
        assertThat(response.isSubmissionConfirmed()).isFalse();
        assertThat(response.getSubmissionReceipt()).isNull();
        verify(events).save(argThat(e -> e.getFromStatus()==ApplicationStatus.DISCOVERED && e.getToStatus()==ApplicationStatus.APPLIED && e.getNotes().contains("No employer receipt")));
        verify(states).deleteByUserIdAndJobId(7L,10L);
    }
    @Test void recordsExistingPreparationAndInvalidatesUnconsumedApprovalWithoutLosingSnapshot() {
        account(); var app=app(ApplicationStatus.REVIEWING); var draft=draft("APPROVED");
        when(records.findByUserIdAndJobId(7L,10L)).thenReturn(Optional.of(app));
        service.report(10L,true);
        assertThat(draft.getStatus()).isEqualTo("USER_REPORTED");
        assertThat(draft.getApproved()).isFalse();
        assertThat(draft.getSnapshotJson()).isEqualTo("unchanged-private-snapshot");
        assertThat(app.getNotes()).isEqualTo("Keep my notes");
        verifyNoInteractions(applications); verify(preparationEvents).save(any());
    }
    @ParameterizedTest @ValueSource(strings={"SUBMIT_QUEUED","SUBMITTING","UNCERTAIN"})
    void cannotOverrideActiveOrUncertainExecution(String status) {
        account(); draft(status);
        assertThatThrownBy(() -> service.report(10L,true)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("uncertain");
        verifyNoInteractions(applications, events); verify(records,never()).save(any());
    }
    @Test void cannotOverrideActiveFillTask() {
        account(); draft("FILLING_DETAILS").setActiveTaskId("active-task");
        assertThatThrownBy(() -> service.report(10L,true)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(applications, events);
    }
    @ParameterizedTest @ValueSource(strings={"APPLIED","OA","INTERVIEW","OFFER","REJECTED"})
    void repeatReportsDoNotRegressLaterStagesOrCreateDuplicateEvents(String status) {
        account(); var app=app(ApplicationStatus.valueOf(status));
        when(records.findByUserIdAndJobId(7L,10L)).thenReturn(Optional.of(app));
        assertThat(service.report(10L,true).getStatus()).isEqualTo(app.getStatus());
        verifyNoInteractions(applications, events); verify(records,never()).save(any());
    }
    @Test void preservesEmployerConfirmedReceipt() {
        account(); var app=app(ApplicationStatus.APPLIED); app.setSubmissionReceipt("receipt-verified"); app.setSubmissionMethod("DIRECT_APPLY");
        draft("SUBMITTED").setReceipt("receipt-verified");
        when(records.findByUserIdAndJobId(7L,10L)).thenReturn(Optional.of(app));
        assertThat(service.report(10L,true).getSubmissionMethod()).isEqualTo("DIRECT_APPLY");
        verifyNoInteractions(events,preparationEvents); verify(drafts,never()).saveAndFlush(any());
    }
    @Test void cannotReopenWithdrawnApplication() {
        account(); when(records.findByUserIdAndJobId(7L,10L)).thenReturn(Optional.of(app(ApplicationStatus.WITHDRAWN)));
        assertThatThrownBy(()->service.report(10L,true)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("withdrawn");
        verifyNoInteractions(events);
    }
    @Test void missingAccountCannotCreateAnything() {
        when(current.getCurrentUserId()).thenReturn(77L);
        assertThatThrownBy(()->service.report(10L,true)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(applications,records,drafts);
    }
    @Test void recordsAnOfferDirectlyWithoutInventingIntermediatePhases(){
        account();var app=app(ApplicationStatus.DISCOVERED);when(records.findById(3L)).thenReturn(Optional.of(app));
        var response=service.recordStage(3L,ApplicationStatus.OFFER,true);
        assertThat(response.getStatus()).isEqualTo(ApplicationStatus.OFFER);assertThat(response.isSubmissionConfirmed()).isFalse();
        assertThat(app.getNotes()).isEqualTo("Keep my notes");
        verify(events).save(argThat(event->event.getFromStatus()==ApplicationStatus.DISCOVERED&&event.getToStatus()==ApplicationStatus.OFFER));
        verifyNoInteractions(applications);
    }
    @Test void manualOutcomeRequiresConfirmationAndRejectsInternalWorkflowStages(){
        assertThatThrownBy(()->service.recordStage(3L,ApplicationStatus.INTERVIEW,false)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.recordStage(3L,ApplicationStatus.REVIEWING,true)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(current,records,events);
    }
    @Test void trackingStatusCannotTargetAnotherCandidatesRecord(){
        account();var app=app(ApplicationStatus.DISCOVERED);app.setUser(User.builder().id(999L).build());when(records.findById(3L)).thenReturn(Optional.of(app));
        assertThatThrownBy(()->service.recordStage(3L,ApplicationStatus.INTERVIEW,true)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("404");
        verifyNoInteractions(events,drafts);verify(records,never()).save(any());
    }
    @Test void laterOutcomePreservesARealEmployerReceipt(){
        account();var app=app(ApplicationStatus.APPLIED);app.setSubmissionReceipt("actual-receipt");app.setSubmissionMethod("DIRECT_APPLY");when(records.findById(3L)).thenReturn(Optional.of(app));
        draft("SUBMITTED").setReceipt("actual-receipt");
        var result=service.recordStage(3L,ApplicationStatus.INTERVIEW,true);
        assertThat(result.getSubmissionReceipt()).isEqualTo("actual-receipt");assertThat(result.getSubmissionMethod()).isEqualTo("DIRECT_APPLY");
        verify(drafts,never()).saveAndFlush(any());
    }
    @Test void directOutcomeInvalidatesUnusedApprovalButKeepsSavedMaterials(){
        account();var app=app(ApplicationStatus.SHORTLISTED);when(records.findById(3L)).thenReturn(Optional.of(app));var draft=draft("APPROVED");
        service.recordStage(3L,ApplicationStatus.INTERVIEW,true);
        assertThat(draft.getApproved()).isFalse();assertThat(draft.getStatus()).isEqualTo("USER_REPORTED");
        assertThat(draft.getSnapshotJson()).isEqualTo("unchanged-private-snapshot");
    }
    @ParameterizedTest @ValueSource(strings={"UNCERTAIN","SUBMITTING","SUBMIT_QUEUED"})
    void manualStatusCannotOverridePendingExecution(String status){
        account();when(records.findById(3L)).thenReturn(Optional.of(app(ApplicationStatus.DISCOVERED)));draft(status);
        assertThatThrownBy(()->service.recordStage(3L,ApplicationStatus.INTERVIEW,true)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(events);verify(records,never()).save(any());
    }
    @ParameterizedTest @ValueSource(strings={"REJECTED","WITHDRAWN"})
    void closedTrackingHistoryCannotBeReopened(String status){
        account();when(records.findById(3L)).thenReturn(Optional.of(app(ApplicationStatus.valueOf(status))));
        assertThatThrownBy(()->service.recordStage(3L,ApplicationStatus.INTERVIEW,true)).isInstanceOf(ResponseStatusException.class);verifyNoInteractions(events);
    }
    @Test void duplicateOutcomeIsIdempotentAndCannotRevertSubmissionToSaved(){
        account();when(records.findById(3L)).thenReturn(Optional.of(app(ApplicationStatus.INTERVIEW)));
        assertThat(service.recordStage(3L,ApplicationStatus.INTERVIEW,true).getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThatThrownBy(()->service.recordStage(3L,ApplicationStatus.SHORTLISTED,true)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(events);verify(records,never()).save(any());
    }
}
