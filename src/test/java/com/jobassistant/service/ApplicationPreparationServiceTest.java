package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import com.jobassistant.service.assistance.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest @ActiveProfiles("test") @Import({ApplicationPreparationService.class,ApplicationService.class,ApplicationPreparationServiceTest.Json.class})
@Transactional(propagation=Propagation.NOT_SUPPORTED)
class ApplicationPreparationServiceTest {
    @org.springframework.boot.test.context.TestConfiguration static class Json {@Bean ObjectMapper mapper(){return new ObjectMapper().findAndRegisterModules();}}
    @Autowired ApplicationPreparationService service;@Autowired UserRepository users;@Autowired JobRepository jobs;
    @Autowired ResumeRepository resumes;@Autowired ApplicationRepository applications;@Autowired ApplicationDraftRepository drafts;
    @Autowired ApplicationExecutionTaskRepository tasks;
    @MockitoBean ApplicationAssistanceProperties executionProperties;@MockitoBean ApplicationBrowserWorkerClient worker;
    @MockitoBean CurrentUserService current;@MockitoBean ApplicationAdapterRegistry adapters;@MockitoBean ResumePdfService pdf;
    User user;Job job;Resume resume;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @AfterEach void stopFixtureTasks(){if(user!=null)jdbc.update("UPDATE application_execution_tasks SET cancelled=true,status='CANCELLED' WHERE draft_id IN (SELECT id FROM application_drafts WHERE user_id=?) AND status IN ('QUEUED','RUNNING')",user.getId());}
    @BeforeEach void setup(){
        user=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").passwordHash("test").name("Candidate").build());
        job=jobs.saveAndFlush(Job.builder().title("Operations analyst").company("Fixture Employer").location("India").source("partner-fixture").sourceJobId(UUID.randomUUID().toString()).applicationUrl("https://employer.example.test/apply/1").build());
        resume=resumes.saveAndFlush(Resume.builder().user(user).title("Original").content("Candidate\n- Managed invoices.").format("TEXT").build());
        when(executionProperties.isEnabled()).thenReturn(true);when(current.getCurrentUserId()).thenReturn(user.getId());when(adapters.capability(any())).thenReturn(new ApplicationAdapterRegistry.Capability("DIRECT_APPLY","fixture","Authorized fixture"));
        lenient().when(adapters.available(eq("fixture"),anyString())).thenReturn(true);
    }
    ReviewedApplication.Input input(Long revision,String phone){return new ReviewedApplication.Input(job.getId(),resume.getId(),null,null,"Candidate","candidate@example.test",phone,Map.of("work_authorization","User-supplied answer"),"TEXT",revision);}
    ReviewedApplication.Approval approval(ApplicationPreparationService.View d){return new ReviewedApplication.Approval(d.revision(),d.hash(),true,d.formHash());}
    @Test void browserPackageRequiresExactOwnerConsentAndPreservesBytesWithoutSubmitting(){
        var draft=service.save(new ReviewedApplication.Input(job.getId(),resume.getId(),null,null,"Candidate","candidate@example.test","123",Map.of(),"TEXT",null,Map.of("given_name","Candidate","family_name","Example","phone_country","India")));
        assertThatThrownBy(()->service.browserPackage(draft.id(),new ReviewedApplication.Approval(draft.revision(),draft.hash(),false))).isInstanceOf(ResponseStatusException.class);
        var exported=service.browserPackage(draft.id(),approval(draft));assertThat(exported.destination()).isEqualTo(job.getApplicationUrl());assertThat(exported.candidate().email()).isEqualTo("candidate@example.test");assertThat(exported.candidate().details()).containsEntry("given_name","Candidate").containsEntry("phone_country","India");assertThat(Base64.getDecoder().decode(exported.resume().base64())).isEqualTo(resume.getContent().getBytes(java.nio.charset.StandardCharsets.UTF_8));assertThat(exported.expiresAt()).isAfter(java.time.Instant.now()).isBefore(java.time.Instant.now().plusSeconds(1801));
        assertThat(service.forJob(job.getId()).status()).isEqualTo(draft.status());assertThat(applications.findByUserId(user.getId()).getFirst().getStatus().name()).isNotEqualTo("APPLIED");verify(adapters,never()).submit(any(),any());
        var updated=service.save(input(draft.revision(),"456"));assertThatThrownBy(()->service.browserPackage(updated.id(),approval(draft))).isInstanceOf(ResponseStatusException.class);
        var other=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").passwordHash("fixture").build());when(current.getCurrentUserId()).thenReturn(other.getId());assertThatThrownBy(()->service.browserPackage(draft.id(),approval(updated))).isInstanceOf(ResponseStatusException.class);
    }
    void enableFill(){when(executionProperties.isEnabled()).thenReturn(true);when(executionProperties.isBrowserWorkerEnabled()).thenReturn(true);when(adapters.capability(any())).thenReturn(new ApplicationAdapterRegistry.Capability("ASSISTED_APPLY","fixture","Authorized fixture"));var config=new ApplicationAssistanceProperties.Target();config.setId("fixture");config.setOrigin("https://employer.example.test");config.setPathPrefix("/apply/");when(adapters.workerTarget(any())).thenReturn(new ApplicationAdapterRegistry.Target(config,new SafeEmployerHttp(config.getOrigin(),config.getPathPrefix(),false)));}
    @Test void fillIsQueuedOwnedReviewedAndNeverCallsSubmission(){
        enableFill();var saved=service.save(input(null,"123"));
        assertThatThrownBy(()->service.fill(saved.id(),new ReviewedApplication.Approval(saved.revision(),saved.hash(),false))).isInstanceOf(ResponseStatusException.class);
        var queued=service.fill(saved.id(),approval(saved));assertThat(queued.taskId()).isNotNull();assertThat(queued.status()).isEqualTo("FILL_QUEUED");assertThat(queued.approved()).isFalse();
        assertThatThrownBy(()->service.save(input(queued.revision(),"456"))).isInstanceOf(ResponseStatusException.class);
        when(worker.prepare(any(),any(),any(),any())).thenAnswer(call->{java.util.function.Consumer<String> progress=call.getArgument(2);progress.accept("DETECTING_FIELDS");progress.accept("FILLING_DETAILS");return new FormPreparation("READY_FOR_REVIEW","Actual fields checked",List.of(),List.of(),"a".repeat(64),job.getApplicationUrl(),1);});
        service.processNextTask();var ready=service.forJob(job.getId());assertThat(ready.taskId()).isNull();assertThat(ready.preparation().ready()).isTrue();assertThat(ready.review().resume().sha256()).isEqualTo(saved.review().resume().sha256());
        var manual=service.manual(saved.id(),approval(ready));assertThat(manual.message()).contains("not shared","unconfirmed");assertThat(manual.receipt()).isNull();assertThat(applications.findByUserId(user.getId()).getFirst().getStatus().name()).isNotEqualTo("APPLIED");verify(adapters,never()).submit(any(),any());
    }
    @Test void queuedFillCanBeCancelledWithoutOpeningABrowserAndOtherUsersCannotControlIt(){
        enableFill();var queued=service.fill(service.save(input(null,"")).id(),approval(service.forJob(job.getId())));
        var other=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").passwordHash("fixture").build());when(current.getCurrentUserId()).thenReturn(other.getId());
        assertThatThrownBy(()->service.cancel(queued.id(),approval(queued))).isInstanceOf(ResponseStatusException.class);assertThatThrownBy(()->service.fill(queued.id(),approval(queued))).isInstanceOf(ResponseStatusException.class);assertThatThrownBy(()->service.manual(queued.id(),approval(queued))).isInstanceOf(ResponseStatusException.class);
        when(current.getCurrentUserId()).thenReturn(user.getId());assertThat(service.cancel(queued.id(),approval(queued)).status()).isEqualTo("CANCELLED");service.processNextTask();verifyNoInteractions(worker);
    }
    @Test void expiredFillSessionIsNotResumedOrSubmittedAutomatically(){enableFill();var saved=service.save(input(null,""));var queued=service.fill(saved.id(),approval(saved));var task=tasks.findById(queued.taskId()).orElseThrow();task.setLeaseUntil(java.time.LocalDateTime.now().minusSeconds(1));tasks.saveAndFlush(task);service.processNextTask();assertThat(service.forJob(job.getId()).status()).isEqualTo("FAILED");verifyNoInteractions(worker);}
    @Test void candidateLinksAndUnknownDetailsAreValidated(){var request=new ReviewedApplication.Input(job.getId(),resume.getId(),null,null,"Candidate","candidate@example.test","",Map.of(),"TEXT",null,Map.of("portfolio","file:///private"));assertThatThrownBy(()->service.save(request)).isInstanceOf(ResponseStatusException.class);}
    @Test void submissionRequiresSeparateUnexpiredApproval(){
        var saved=service.save(input(null,""));assertThatThrownBy(()->service.submit(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);
        var approved=service.approve(saved.id(),approval(saved));var persisted=drafts.findById(approved.id()).orElseThrow();persisted.setApprovalExpiresAt(java.time.LocalDateTime.now().minusSeconds(1));drafts.saveAndFlush(persisted);
        var expired=service.forJob(job.getId());assertThatThrownBy(()->service.submit(expired.id(),approval(expired))).isInstanceOf(ResponseStatusException.class);verify(adapters,never()).submit(any(),any());
    }
    @Test void browserApprovalRequiresActualCurrentFormHash(){
        enableFill();var saved=service.save(input(null,""));assertThatThrownBy(()->service.approve(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);
        when(worker.prepare(any(),any(),any(),any())).thenReturn(new FormPreparation("READY_FOR_REVIEW","Checked",List.of(),List.of(),"a".repeat(64),job.getApplicationUrl(),1));service.fill(saved.id(),approval(saved));service.processNextTask();var ready=service.forJob(job.getId());
        assertThatThrownBy(()->service.approve(ready.id(),new ReviewedApplication.Approval(ready.revision(),ready.hash(),true,"b".repeat(64)))).isInstanceOf(ResponseStatusException.class);
        var d=drafts.findById(ready.id()).orElseThrow();d.setPreparedAt(java.time.LocalDateTime.now().minusMinutes(11));drafts.saveAndFlush(d);var expired=service.forJob(job.getId());assertThatThrownBy(()->service.approve(expired.id(),approval(expired))).isInstanceOf(ResponseStatusException.class);verify(worker,never()).submit(any(),any(),any(),any(),any(),any());
    }
    @Test void interruptedClaimedSubmissionBecomesUncertainWithoutRetry(){
        var saved=service.save(input(null,""));var approved=service.approve(saved.id(),approval(saved));var queued=service.submit(saved.id(),approval(approved));var task=tasks.findById(queued.taskId()).orElseThrow();task.setStatus("RUNNING");task.setLeaseUntil(java.time.LocalDateTime.now().minusSeconds(1));tasks.saveAndFlush(task);
        service.processNextTask();var result=service.forJob(job.getId());assertThat(result.status()).isEqualTo("UNCERTAIN");assertThatThrownBy(()->service.submit(result.id(),approval(result))).isInstanceOf(ResponseStatusException.class);assertThatThrownBy(()->service.save(input(result.revision(),"new"))).isInstanceOf(ResponseStatusException.class);verify(adapters,never()).submit(any(),any());
    }
    @Test void queuedApprovalExpiryDoesNotSendARequest(){var saved=service.save(input(null,""));var approved=service.approve(saved.id(),approval(saved));var queued=service.submit(saved.id(),approval(approved));var d=drafts.findById(queued.id()).orElseThrow();d.setApprovalExpiresAt(java.time.LocalDateTime.now().minusSeconds(1));drafts.saveAndFlush(d);service.processNextTask();assertThat(service.forJob(job.getId()).status()).isEqualTo("FAILED");verify(adapters,never()).submit(any(),any());}
    @Test void privateDraftDeletionKeepsOriginalResumeAndTracker(){var saved=service.save(input(null,""));assertThatThrownBy(()->service.discard(saved.id(),new ReviewedApplication.Approval(saved.revision(),saved.hash(),false))).isInstanceOf(ResponseStatusException.class);service.discard(saved.id(),approval(saved));assertThat(service.forJob(job.getId())).isNull();assertThat(resumes.findById(resume.getId())).isPresent();assertThat(applications.findByUserId(user.getId())).hasSize(1);assertThatThrownBy(()->service.discard(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);}
    @Test void pendingAndUncertainEvidenceCannotBeDeleted(){var saved=service.save(input(null,""));var approved=service.approve(saved.id(),approval(saved));var queued=service.submit(saved.id(),approval(approved));assertThatThrownBy(()->service.discard(queued.id(),approval(queued))).isInstanceOf(ResponseStatusException.class);}
    @Test void reportedSubmissionCannotBePreparedApprovedOrDiscardedAgain(){
        var saved=service.save(input(null,"")); var draft=drafts.findById(saved.id()).orElseThrow();
        draft.setStatus("USER_REPORTED");draft.setApproved(false);drafts.saveAndFlush(draft);
        var reported=service.forJob(job.getId());
        assertThatThrownBy(()->service.save(input(reported.revision(),""))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.approve(reported.id(),approval(reported))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.browserPackage(reported.id(),approval(reported))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.discard(reported.id(),approval(reported))).isInstanceOf(ResponseStatusException.class);
        verify(adapters,never()).submit(any(),any());
    }
    @Test void submittedApplicationWithoutDraftCannotCreateAnotherPreparation(){
        applications.saveAndFlush(Application.builder().user(user).job(job).status(com.jobassistant.enums.ApplicationStatus.APPLIED).submissionMethod("USER_REPORTED").build());
        assertThatThrownBy(()->service.save(input(null,""))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("already submitted");
        assertThat(drafts.findByUserIdAndJobId(user.getId(),job.getId())).isEmpty();
    }
    @Test void manuallyAdvancedTrackerCannotReuseAnOldUnsubmittedPreparation(){
        var saved=service.save(input(null,""));var app=applications.findByUserIdAndJobId(user.getId(),job.getId()).orElseThrow();
        app.setStatus(com.jobassistant.enums.ApplicationStatus.APPLIED);applications.saveAndFlush(app);
        assertThatThrownBy(()->service.approve(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.browserPackage(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);
        assertThat(service.forJob(job.getId()).review().resume().preview()).contains("Managed invoices");
    }
    ApplicationPreparationService.View submitAndRun(ApplicationPreparationService.View saved){var approved=service.approve(saved.id(),approval(saved));var queued=service.submit(saved.id(),approval(approved));assertThat(queued.status()).isEqualTo("SUBMIT_QUEUED");assertThat(queued.approved()).isFalse();service.processNextTask();return service.forJob(job.getId());}
    @Test void snapshotsAreImmutableAndEditsInvalidateExactPayloadApproval(){
        var saved=service.save(input(null,"123"));assertThat(saved.status()).isEqualTo("AWAITING_REVIEW");assertThat(saved.review().resume().preview()).contains("Managed invoices");
        resume.setContent("Later library edit");resumes.saveAndFlush(resume);assertThat(service.forJob(job.getId()).review().resume().preview()).contains("Managed invoices");
        var approved=service.approve(saved.id(),approval(saved));assertThat(approved.approved()).isTrue();
        var edited=service.save(input(approved.revision(),"456"));assertThat(edited.approved()).isFalse();assertThat(edited.hash()).isNotEqualTo(approved.hash());
        assertThatThrownBy(()->service.submit(saved.id(),approval(approved))).isInstanceOf(ResponseStatusException.class);verify(adapters,never()).submit(any(),any());
        assertThat(service.attachment(saved.id()).sha256()).isEqualTo(edited.review().resume().sha256());
    }
    @Test void ownershipAndRequiredFieldsAreEnforced(){
        var saved=service.save(input(null,""));var other=users.saveAndFlush(User.builder().email(UUID.randomUUID()+"@example.test").passwordHash("test").build());when(current.getCurrentUserId()).thenReturn(other.getId());
        assertThat(service.forJob(job.getId())).isNull();assertThatThrownBy(()->service.approve(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);assertThatThrownBy(()->service.attachment(saved.id())).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.save(input(null,""))).isInstanceOf(ResponseStatusException.class);
        when(current.getCurrentUserId()).thenReturn(user.getId());var incomplete=service.save(new ReviewedApplication.Input(job.getId(),null,null,null,"","","",Map.of(),"TEXT",saved.revision()));
        assertThat(incomplete.status()).isEqualTo("PREPARING");assertThat(incomplete.unresolved()).hasSize(3);assertThatThrownBy(()->service.approve(incomplete.id(),approval(incomplete))).isInstanceOf(ResponseStatusException.class);
    }
    @Test void confirmedReceiptUpdatesOneTrackerAndCannotBeSubmittedAgain(){
        when(adapters.submit(any(),any())).thenReturn(new ReviewedApplication.Result("SUBMITTED","receipt-123","Confirmed"));var saved=service.save(input(null,""));
        assertThatThrownBy(()->service.submit(saved.id(),new ReviewedApplication.Approval(saved.revision(),saved.hash(),false))).isInstanceOf(ResponseStatusException.class);
        var result=submitAndRun(saved);assertThat(result.status()).isEqualTo("SUBMITTED");assertThat(result.receipt()).isEqualTo("receipt-123");
        assertThat(applications.findByUserId(user.getId())).hasSize(1).allSatisfy(a->{assertThat(a.getStatus().name()).isEqualTo("APPLIED");assertThat(a.getSubmissionReceipt()).isEqualTo("receipt-123");});
        assertThatThrownBy(()->service.submit(result.id(),approval(result))).isInstanceOf(ResponseStatusException.class);verify(adapters,times(1)).submit(any(),any());
    }
    @Test void uncertainAttemptsCannotBeRetriedOrEditedAndExternalHandoffIsNeverApplied(){
        when(adapters.submit(any(),any())).thenReturn(new ReviewedApplication.Result("UNCERTAIN",null,"Check with employer"));var saved=service.save(input(null,""));var result=submitAndRun(saved);
        assertThat(result.status()).isEqualTo("UNCERTAIN");assertThatThrownBy(()->service.submit(result.id(),approval(result))).isInstanceOf(ResponseStatusException.class);assertThatThrownBy(()->service.save(input(result.revision(),"new"))).isInstanceOf(ResponseStatusException.class);
        assertThat(applications.findByUserId(user.getId()).getFirst().getStatus().name()).isEqualTo("DISCOVERED");
    }
    @Test void unsupportedSubmissionUsesReviewedExternalHandoff(){
        when(adapters.capability(any())).thenReturn(new ApplicationAdapterRegistry.Capability("EXTERNAL_APPLY",null,"External"));var saved=service.save(input(null,""));
        assertThatThrownBy(()->service.submit(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);var result=service.handoff(saved.id(),approval(saved));
        assertThat(result.status()).isEqualTo("USER_ACTION_REQUIRED");assertThat(result.receipt()).isNull();assertThat(applications.findByUserId(user.getId()).getFirst().getStatus().name()).isEqualTo("DISCOVERED");verify(adapters,never()).submit(any(),any());
    }
    @Test void destinationChangesInvalidateApproval(){var saved=service.save(input(null,""));job.setApplicationUrl("https://other.example.test/apply/1");jobs.saveAndFlush(job);assertThatThrownBy(()->service.submit(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);verify(adapters,never()).submit(any(),any());}
    @Test void concurrentAttemptsClaimOnceBeforeExternalRequest()throws Exception{
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        when(adapters.submit(any(),any())).thenAnswer(invocation->{entered.countDown();if(!release.await(15,TimeUnit.SECONDS))throw new IllegalStateException("Fixture timeout");return new ReviewedApplication.Result("SUBMITTED","concurrent-receipt","Confirmed");});
        var saved=service.save(input(null,""));var approved=service.approve(saved.id(),approval(saved));var queued=service.submit(saved.id(),approval(approved));try(var pool=Executors.newFixedThreadPool(2)){
            var first=pool.submit(()->service.processNextTask());assertThat(entered.await(15,TimeUnit.SECONDS)).isTrue();
            try{assertThatThrownBy(()->service.submit(saved.id(),approval(saved))).isInstanceOf(ResponseStatusException.class);}finally{release.countDown();}
            first.get(15,TimeUnit.SECONDS);assertThat(service.forJob(job.getId()).status()).isEqualTo("SUBMITTED");
        }verify(adapters,times(1)).submit(any(),any());assertThat(applications.findByUserId(user.getId())).hasSize(1);
    }
}
