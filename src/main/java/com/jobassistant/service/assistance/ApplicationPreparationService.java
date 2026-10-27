package com.jobassistant.service.assistance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import com.jobassistant.service.*;
import com.jobassistant.enums.ApplicationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Supplier;

@Service @RequiredArgsConstructor
public class ApplicationPreparationService {
    private final CurrentUserService current;
    private final UserRepository users;private final JobRepository jobs;private final ResumeRepository resumes;
    private final WorkspaceItemRepository documents;private final ApplicationDraftRepository drafts;
    private final ApplicationPreparationEventRepository events;private final ApplicationService applications;
    private final ApplicationRepository applicationRepository;private final ApplicationEventRepository applicationEvents;
    private final ApplicationAdapterRegistry adapters;private final ResumePdfService pdf;private final ObjectMapper mapper;
    private final PlatformTransactionManager transactionManager;
    private final ApplicationExecutionTaskRepository tasks;
    private final ApplicationAssistanceProperties executionProperties;
    private final ApplicationBrowserWorkerClient worker;

    public record AttachmentView(String name,String contentType,String sha256,int bytes,String preview){}
    public record Review(String employer,String jobTitle,String source,String destination,String name,String email,String phone,
                         AttachmentView resume,String coverLetter,Map<String,String> answers,Long resumeId,Long versionId,Long coverLetterId,Map<String,String> details){}
    public record EventView(String status,String payloadHash,String attemptId,LocalDateTime createdAt){}
    public record Summary(Long id,Long jobId,String status,String capability,LocalDateTime updatedAt){}
    public record BrowserCandidate(String name,String email,String phone,Map<String,String> details){}
    public record BrowserAttachment(String name,String contentType,String base64,String sha256){}
    public record BrowserPackage(int schemaVersion,Long draftId,Long revision,String payloadHash,String destination,String employer,String jobTitle,
                                 java.time.Instant expiresAt,BrowserCandidate candidate,BrowserAttachment resume,String coverLetter,Map<String,String> answers){}
    public record View(Long id,Long jobId,Long revision,String hash,String status,boolean approved,String capability,String adapterId,
                       String destination,String receipt,String message,List<String> unresolved,Review review,List<EventView> events,FormPreparation preparation,String taskId,String formHash,LocalDateTime preparationExpiresAt,LocalDateTime approvalExpiresAt,String taskAction){}
    private <T>T tx(Supplier<T> work){return new TransactionTemplate(transactionManager).execute(status->work.get());}
    private void lockUser(Long user){users.findForApplicationCreation(user).orElseThrow(()->error(404,"Account not found"));}
    private ApplicationDraft owned(Long id,Long user){return drafts.findOwnedForUpdate(id,user).orElseThrow(()->error(404,"Application preparation not found"));}
    public ApplicationAdapterRegistry.Capability capability(Long jobId){return adapters.capability(jobs.findById(jobId).orElseThrow(()->error(404,"Job not found")));}
    public View forJob(Long jobId){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var draft=drafts.findByUserIdAndJobId(user,jobId).orElse(null);if(draft==null)return null;
        draft=owned(draft.getId(),user);recoverUncertain(draft);return view(draft);
    });}
    public List<View> list(){Long user=current.getCurrentUserId();return tx(()->drafts.findByUserId(user).stream().filter(d->d.getSnapshotJson()!=null).map(this::view).toList());}
    public List<Summary> summaries(){Long user=current.getCurrentUserId();return tx(()->drafts.findByUserId(user).stream().filter(d->d.getSnapshotJson()!=null).map(d->new Summary(d.getId(),d.getJob().getId(),d.getStatus(),d.getCapability(),d.getUpdatedAt())).toList());}
    public View save(ReviewedApplication.Input input){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);Job job=jobs.findById(input.jobId()).orElseThrow(()->error(404,"Job not found"));
        ensureNotSubmitted(user,job.getId());
        if(!Boolean.TRUE.equals(job.getIsActive()))throw error(409,"This posting is no longer available");
        var draft=drafts.findByUserIdAndJobId(user,job.getId()).orElse(null);
        if(draft!=null){draft=owned(draft.getId(),user);checkRevision(draft,input.revision());if(draft.getActiveTaskId()!=null||List.of("SUBMITTING","SUBMITTED","UNCERTAIN","USER_REPORTED").contains(draft.getStatus()))throw error(409,"Cancel preparation first, or wait for the submitted/uncertain outcome to be resolved");}
        else{if(input.revision()!=null)throw error(409,"Preparation changed; reload it");draft=new ApplicationDraft();draft.setUser(users.findById(user).orElseThrow());draft.setJob(job);}
        ReviewedApplication snapshot=build(job,user,input);String json=serialize(snapshot);
        draft.setResume(input.resumeId()!=null?resumes.findById(input.resumeId()).orElseThrow():input.versionId()!=null?documents.findByIdAndUserId(input.versionId(),user).orElseThrow().getResume():null);
        draft.setSnapshotJson(json);draft.setVersionHash(hash(json.getBytes(StandardCharsets.UTF_8)));
        draft.setDestinationUrl(snapshot.destination());draft.setCapability(snapshot.capability());draft.setAdapterId(snapshot.adapterId());
        draft.setApproved(false);draft.setApprovalTimestamp(null);draft.setApprovalExpiresAt(null);draft.setApprovalUsedAt(null);draft.setApprovalFormHash(null);draft.setPreparedAt(null);draft.setAttemptId(null);draft.setReceipt(null);
        List<String> unresolved=unresolved(snapshot);draft.setUnresolvedFields(serialize(unresolved));draft.setProposedFields("{}");
        draft.setStatus(unresolved.isEmpty()?"AWAITING_REVIEW":"PREPARING");draft.setResultMessage("Saved privately. Review the exact details and attachment before proceeding.");
        draft=drafts.saveAndFlush(draft);applications.create(job.getId(),user);event(draft);return view(draft);
    });}
    public View approve(Long id,ReviewedApplication.Approval approval){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,approval);readyForSubmission(d,approval.formHash());d.setApproved(true);d.setApprovalTimestamp(LocalDateTime.now());d.setApprovalExpiresAt(LocalDateTime.now().plusMinutes(5));d.setApprovalUsedAt(null);d.setApprovalFormHash(approval.formHash());d.setStatus("APPROVED");drafts.saveAndFlush(d);event(d);return view(d);
    });}
    public View handoff(Long id,ReviewedApplication.Approval approval){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,approval);
        if(!"EXTERNAL_APPLY".equals(d.getCapability()))throw error(409,"Use the supported reviewed submission action for this method");
        d.setApproved(true);d.setApprovalTimestamp(LocalDateTime.now());d.setStatus("USER_ACTION_REQUIRED");d.setResultMessage("Materials reviewed. Complete the employer form yourself. Submission has not been confirmed.");drafts.saveAndFlush(d);event(d);return view(d);
    });}
    public View submit(Long id,ReviewedApplication.Approval approval){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,approval);readyForSubmission(d,approval.formHash());
        if(!Boolean.TRUE.equals(d.getApproved())||d.getApprovalUsedAt()!=null||d.getApprovalExpiresAt()==null||!d.getApprovalExpiresAt().isAfter(LocalDateTime.now()))throw error(409,"Approval is missing, used or expired. Review and explicitly approve this application again");
        if(!Objects.equals(d.getApprovalFormHash(),approval.formHash()))throw error(409,"Approve the exact observed employer form");
        var snapshot=read(d);var capability=adapters.capability(d.getJob());
        if(!List.of("DIRECT_APPLY","ASSISTED_APPLY").contains(d.getCapability())||!adapters.available(d.getAdapterId(),d.getDestinationUrl())||!Objects.equals(capability.adapterId(),snapshot.adapterId())||!capability.method().equals(snapshot.capability()))throw error(409,"This destination has no matching authorized submission integration");
        d.setApprovalUsedAt(LocalDateTime.now());d.setApproved(false);queue(d,"SUBMIT");return view(d);
    });}
    private void readyForSubmission(ApplicationDraft d,String reviewedFormHash){
        var snapshot=read(d);if(!hash(serialize(snapshot).getBytes(StandardCharsets.UTF_8)).equals(d.getVersionHash()))throw error(409,"The saved payload changed after review");if(snapshot.resume()==null||!hash(snapshot.resume().bytes()).equals(snapshot.resume().sha256()))throw error(409,"The exact saved resume failed its integrity check");
        if("ASSISTED_APPLY".equals(d.getCapability())){
            var report=report(d);if(report==null||!report.ready()||d.getPreparedAt()==null||!d.getPreparedAt().plusMinutes(10).isAfter(LocalDateTime.now()))throw error(409,"Fill and review a current employer form before approving submission");
            if(!Objects.equals(reportHash(d),reviewedFormHash))throw error(409,"Approve the exact observed fields and attachment");
        }
    }
    private String reportHash(ApplicationDraft d){var report=report(d);return report==null?null:hash(serialize(report).getBytes(StandardCharsets.UTF_8));}
    public ReviewedApplication.Attachment attachment(Long id){Long user=current.getCurrentUserId();return tx(()->{var a=read(owned(id,user)).resume();if(a==null)throw error(404,"No resume attachment selected");return a;});}
    public BrowserPackage browserPackage(Long id,ReviewedApplication.Approval consent){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,consent);var snapshot=read(d);var attachment=snapshot.resume();
        if(attachment==null||!hash(attachment.bytes()).equals(attachment.sha256()))throw error(409,"The saved resume failed its integrity check");
        var destination=java.net.URI.create(snapshot.destination());
        if(!"https".equals(destination.getScheme())||destination.getUserInfo()!=null||destination.getHost()==null)throw error(409,"Browser autofill requires the reviewed HTTPS employer destination");
        var audit=new ApplicationPreparationEvent();audit.setDraft(d);audit.setStatus("BROWSER_AUTOFILL_EXPORTED");audit.setPayloadHash(d.getVersionHash());events.save(audit);
        return new BrowserPackage(1,d.getId(),d.getRevision(),d.getVersionHash(),snapshot.destination(),snapshot.employer(),snapshot.jobTitle(),java.time.Instant.now().plusSeconds(1800),
            new BrowserCandidate(snapshot.name(),snapshot.email(),snapshot.phone(),snapshot.details()),new BrowserAttachment(attachment.name(),attachment.contentType(),attachment.base64(),attachment.sha256()),snapshot.coverLetter(),snapshot.answers());
    });}
    private void checkRevision(ApplicationDraft d,Long revision){if(revision==null||!revision.equals(d.getRevision()))throw error(409,"Preparation changed. Reload the latest revision before editing or approving");}
    private void checkApproval(ApplicationDraft d,ReviewedApplication.Approval approval){
        checkRevision(d,approval.revision());
        ensureNotSubmitted(d.getUser().getId(),d.getJob().getId());
        if(!approval.approve()||!Objects.equals(approval.hash(),d.getVersionHash()))throw error(409,"Approve the exact reviewed application payload");
        if(d.getActiveTaskId()!=null||!List.of("AWAITING_REVIEW","READY_FOR_REVIEW","APPROVED","FAILED","USER_ACTION_REQUIRED","UNSUPPORTED","CANCELLED").contains(d.getStatus()))throw error(409,"This application is not available for another submission attempt");
        var snapshot=read(d);if(!unresolved(snapshot).isEmpty())throw error(422,"Complete all required candidate details and select a resume");
        if(!Boolean.TRUE.equals(d.getJob().getIsActive())||!Objects.equals(d.getJob().getApplicationUrl(),snapshot.destination()))throw error(409,"The job or its destination changed. Prepare and review again");
        if(!hash(serialize(snapshot).getBytes(StandardCharsets.UTF_8)).equals(d.getVersionHash()))throw error(409,"The stored payload does not match its approval hash");
    }
    private void ensureNotSubmitted(Long user,Long job){
        applicationRepository.findByUserIdAndJobId(user,job).ifPresent(app->{
            if(app.getSubmissionReceipt()!=null||!List.of(ApplicationStatus.DISCOVERED,ApplicationStatus.SHORTLISTED,ApplicationStatus.REVIEWING,ApplicationStatus.READY_TO_APPLY).contains(app.getStatus()))
                throw error(409,"This application is already submitted or closed. Review its tracker history before another application.");
        });
    }
    private void recoverUncertain(ApplicationDraft d){
        if("SUBMITTING".equals(d.getStatus())&&d.getUpdatedAt().isBefore(LocalDateTime.now().minusMinutes(5))){d.setStatus("UNCERTAIN");d.setResultMessage("The attempt was interrupted. Confirm its outcome with the employer before any further action.");drafts.saveAndFlush(d);event(d);}
    }
    private ReviewedApplication build(Job job,Long user,ReviewedApplication.Input input){
        var capability=adapters.capability(job);if("UNAVAILABLE".equals(capability.method()))throw error(409,capability.explanation());
        String destination=job.getApplicationUrl();try{var uri=java.net.URI.create(destination);if(uri.getUserInfo()!=null||uri.getHost()==null||(!"https".equals(uri.getScheme())&&capability.adapterId()==null)||uri.getFragment()!=null)throw new IllegalArgumentException();}catch(RuntimeException e){throw error(422,"This job has no supported secure application destination");}
        if(input.resumeId()!=null&&input.versionId()!=null)throw error(400,"Select either an original or a tailored version");
        ReviewedApplication.Attachment attachment=null;
        if(input.resumeId()!=null||input.versionId()!=null){
            String content,source,originalSource;
            if(input.versionId()!=null){var version=documents.findByIdAndUserId(input.versionId(),user).filter(v->v.getKind()==WorkspaceItem.Kind.RESUME_VERSION&&v.isReviewed()).orElseThrow(()->error(404,"Reviewed resume version not found"));content=version.getContent();source=version.getLatexSource();originalSource=version.getOriginalLatexSource();}
            else{var resume=resumes.findById(input.resumeId()).filter(r->r.getUser().getId().equals(user)).orElseThrow(()->error(404,"Original resume not found"));content=resume.getContent();source=resume.getLatexSource();originalSource=source;}
            boolean asPdf="PDF".equals(input.format());byte[] bytes=asPdf?pdf.export(originalSource,source,content).bytes():content.getBytes(StandardCharsets.UTF_8);
            if(bytes.length>8_000_000)throw error(413,"The resume attachment exceeds 8 MB");
            attachment=new ReviewedApplication.Attachment(asPdf?"resume.pdf":"resume.txt",asPdf?"application/pdf":"text/plain",Base64.getEncoder().encodeToString(bytes),hash(bytes),content);
        }
        String letter=null;if(input.coverLetterId()!=null)letter=documents.findByIdAndUserId(input.coverLetterId(),user).filter(d->d.getKind()==WorkspaceItem.Kind.COVER_LETTER).orElseThrow(()->error(404,"Cover letter not found")).getContent();
        Map<String,String> answers=new TreeMap<>();if(input.answers()!=null)input.answers().forEach((key,value)->answers.put(key,Objects.toString(value,"")));
        Map<String,String> details=new TreeMap<>();if(input.details()!=null)input.details().forEach((key,value)->{
            if(!Set.of("location","linkedin","github","portfolio","education","experience","skills","given_name","family_name","phone_country").contains(key))throw error(400,"Unsupported candidate detail");
            String detail=Objects.toString(value,"").trim();
            if(Set.of("linkedin","github","portfolio").contains(key)&&!detail.isBlank())try{var uri=java.net.URI.create(detail);if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException();}catch(RuntimeException invalid){throw error(422,"Candidate profile links must be valid HTTPS URLs");}
            details.put(key,detail);
        });
        return new ReviewedApplication(job.getId(),job.getCompany(),job.getTitle(),job.getSource(),destination,capability.adapterId(),capability.method(),input.name().trim(),input.email().trim(),Objects.toString(input.phone(),"").trim(),attachment,letter,answers,input.resumeId(),input.versionId(),input.coverLetterId(),details);
    }
    private List<String> unresolved(ReviewedApplication s){List<String> fields=new ArrayList<>();if(s.name().isBlank())fields.add("Full name");if(!s.email().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))fields.add("Valid email address");if(s.resume()==null)fields.add("Resume attachment");return fields;}
    private ReviewedApplication read(ApplicationDraft d){try{return mapper.readValue(d.getSnapshotJson(),ReviewedApplication.class);}catch(Exception e){throw error(409,"This older preparation needs to be created again through the reviewed workflow");}}
    private String serialize(Object value){try{return mapper.writeValueAsString(value);}catch(Exception e){throw error(400,"The application payload could not be saved");}}
    public static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException("SHA-256 unavailable");}}
    private void event(ApplicationDraft d){var e=new ApplicationPreparationEvent();e.setDraft(d);e.setStatus(d.getStatus());e.setPayloadHash(d.getVersionHash());e.setAttemptId(d.getAttemptId());events.save(e);}
    private View view(ApplicationDraft d){var s=read(d);var a=s.resume();AttachmentView attachment=a==null?null:new AttachmentView(a.name(),a.contentType(),a.sha256(),a.bytes().length,a.preview());
        var review=new Review(s.employer(),s.jobTitle(),s.source(),s.destination(),s.name(),s.email(),s.phone(),attachment,s.coverLetter(),s.answers(),s.resumeId(),s.versionId(),s.coverLetterId(),s.details());
        var report=report(d);List<String> missing=new ArrayList<>(unresolved(s));if(report!=null)missing.addAll(report.missing());
        return new View(d.getId(),d.getJob().getId(),d.getRevision(),d.getVersionHash(),d.getStatus(),Boolean.TRUE.equals(d.getApproved()),d.getCapability(),d.getAdapterId(),d.getDestinationUrl(),d.getReceipt(),d.getResultMessage(),missing,review,events.findByDraftIdOrderByIdAsc(d.getId()).stream().map(e->new EventView(e.getStatus(),e.getPayloadHash(),e.getAttemptId(),e.getCreatedAt())).toList(),report,d.getActiveTaskId(),reportHash(d),d.getPreparedAt()==null?null:d.getPreparedAt().plusMinutes(10),d.getApprovalExpiresAt(),d.getActiveTaskId()==null?null:tasks.findById(d.getActiveTaskId()).map(ApplicationExecutionTask::getAction).orElse(null));
    }
    private FormPreparation report(ApplicationDraft d){try{return d.getProposedFields()!=null&&d.getProposedFields().contains("schemaHash")?mapper.readValue(d.getProposedFields(),FormPreparation.class):null;}catch(Exception e){throw error(409,"The prepared form report could not be read. Prepare the form again");}}

    public View fill(Long id,ReviewedApplication.Approval consent){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,consent);
        if(!"ASSISTED_APPLY".equals(d.getCapability())||!executionProperties.isBrowserWorkerEnabled())throw error(409,"Browser filling is not enabled for this authorized workflow. Continue manually");
        adapters.workerTarget(read(d));d.setApproved(false);d.setApprovalTimestamp(null);d.setApprovalExpiresAt(null);d.setApprovalUsedAt(null);d.setApprovalFormHash(null);d.setPreparedAt(null);d.setAttemptId(null);d.setProposedFields("{}");
        queue(d,"FILL");return view(d);
    });}
    public View cancel(Long id,ReviewedApplication.Approval request){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkRevision(d,request.revision());if(!Objects.equals(request.hash(),d.getVersionHash()))throw error(409,"The preparation changed");
        if(d.getActiveTaskId()==null)throw error(409,"There is no active operation to cancel");
        var task=tasks.findById(d.getActiveTaskId()).orElseThrow();if("SUBMIT".equals(task.getAction())&&"RUNNING".equals(task.getStatus()))throw error(409,"The submission worker already claimed this request. Check its result rather than cancelling or retrying");task.setCancelled(true);task.setStatus("CANCELLED");tasks.saveAndFlush(task);
        d.setActiveTaskId(null);d.setApproved(false);d.setApprovalExpiresAt(null);d.setStatus("CANCELLED");d.setResultMessage("Preparation cancelled. No final submission was requested.");drafts.saveAndFlush(d);event(d);return view(d);
    });}
    public View manual(Long id,ReviewedApplication.Approval consent){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,consent);if(report(d)==null)throw error(409,"Prepare the permitted form before reviewing its manual continuation");
        d.setApproved(false);d.setApprovalExpiresAt(null);d.setApprovalFormHash(null);d.setStatus("USER_ACTION_REQUIRED");d.setResultMessage("The isolated browser is closed. Its filled state is not shared with your browser. Open the employer form, re-enter the reviewed values and attach the downloaded saved resume yourself. Submission remains unconfirmed.");drafts.saveAndFlush(d);event(d);return view(d);
    });}
    private void queue(ApplicationDraft d,String action){
        var active=List.of("QUEUED","RUNNING");if(tasks.countByDraftUserIdAndStatusIn(d.getUser().getId(),active)>=2||tasks.countByStatusIn(active)>=100)throw error(429,"Application worker capacity is busy. Wait for your current preparations before starting another");
        var task=new ApplicationExecutionTask();task.setId(UUID.randomUUID().toString());task.setDraft(d);task.setPayloadHash(d.getVersionHash());task.setAction(action);task.setStatus("QUEUED");task.setCreatedAt(LocalDateTime.now());task.setLeaseUntil(LocalDateTime.now().plusMinutes(3));tasks.saveAndFlush(task);
        d.setActiveTaskId(task.getId());d.setStatus(action.equals("FILL")?"FILL_QUEUED":"SUBMIT_QUEUED");if(action.equals("SUBMIT"))d.setAttemptId(task.getId());d.setResultMessage(action.equals("FILL")?"Waiting for an isolated browser worker. No final submission is authorized.":"Your exact approval was consumed once. Waiting for the authorized submission worker.");drafts.saveAndFlush(d);event(d);
    }
    private record Work(String id,Long draft,Long user,String hash,String action,String schema,ReviewedApplication application){}
    public void processNextTask(){
        if(!executionProperties.isEnabled())return;
        recoverExpiredTasks();
        Work work=tx(()->{
            var candidate=tasks.findFirstByStatusOrderByCreatedAtAsc("QUEUED").orElse(null);if(candidate==null)return null;lockUser(candidate.getDraft().getUser().getId());if(tasks.claim(candidate.getId())!=1)return null;
            var task=tasks.findById(candidate.getId()).orElseThrow();var d=task.getDraft();Long user=d.getUser().getId();lockUser(user);d=owned(d.getId(),user);
            if(!Objects.equals(d.getActiveTaskId(),task.getId())||!Objects.equals(d.getVersionHash(),task.getPayloadHash())){task.setStatus("CANCELLED");tasks.save(task);return null;}
            if("SUBMIT".equals(task.getAction())){
                try{readyForSubmission(d,d.getApprovalFormHash());if(d.getApprovalUsedAt()==null||d.getApprovalExpiresAt()==null||!d.getApprovalExpiresAt().isAfter(LocalDateTime.now())||!Boolean.TRUE.equals(d.getJob().getIsActive())||!Objects.equals(d.getJob().getApplicationUrl(),d.getDestinationUrl()))throw error(409,"Approval or destination changed");var supported=adapters.capability(d.getJob());if(!Objects.equals(supported.adapterId(),d.getAdapterId())||!supported.method().equals(d.getCapability()))throw error(409,"Authorized support changed");}
                catch(RuntimeException invalid){task.setStatus("FAILED");tasks.saveAndFlush(task);d.setActiveTaskId(null);d.setStatus("FAILED");d.setResultMessage("Approval expired or the destination/form changed before execution. No submission was started. Prepare and approve again.");drafts.saveAndFlush(d);event(d);return null;}
            }
            d.setStatus(task.getAction().equals("FILL")?"OPENING_FORM":"SUBMITTING");drafts.saveAndFlush(d);event(d);var observed=report(d);return new Work(task.getId(),d.getId(),user,task.getPayloadHash(),task.getAction(),observed==null?null:observed.schemaHash(),read(d));
        });
        if(work==null)return;
        FormPreparation prepared=null;ReviewedApplication.Result submitted=null;
        try{
            if(work.action().equals("FILL"))prepared=worker.prepare(adapters.workerTarget(work.application()),work.application(),status->taskProgress(work,status),()->cancelled(work));
            else if(work.application().capability().equals("ASSISTED_APPLY"))submitted=worker.submit(adapters.workerTarget(work.application()),work.application(),work.schema(),work.id(),status->taskProgress(work,status),()->cancelled(work));
            else submitted=adapters.submit(work.application(),work.id());
        }catch(RuntimeException failure){if(work.action().equals("FILL"))prepared=new FormPreparation("FAILED","The permitted form could not be prepared. No final submission occurred.",List.of(),List.of("Worker failed"),null,null,0);else submitted=new ReviewedApplication.Result("UNCERTAIN",null,"The attempt ended without a definitive receipt. Automatic retry is disabled.");}
        if(work.action().equals("FILL")&&prepared==null)prepared=new FormPreparation("FAILED","The worker returned no actual field evidence. No final submission occurred.",List.of(),List.of("No browser report was returned"),null,null,0);
        FormPreparation result=prepared;ReviewedApplication.Result outcome=submitted;
        tx(()->{
            lockUser(work.user());var d=owned(work.draft(),work.user());var task=tasks.findById(work.id()).orElseThrow();
            if(!Objects.equals(d.getActiveTaskId(),work.id())||task.isCancelled()||!Objects.equals(d.getVersionHash(),work.hash()))return null;
            if(work.action().equals("FILL")){
                d.setProposedFields(serialize(result));d.setPreparedAt(LocalDateTime.now());d.setUnresolvedFields(serialize(result.missing()));d.setStatus(result.status());d.setResultMessage(result.message());
            }else{
                var checked=outcome;
                if(checked==null||!Set.of("SUBMITTED","FAILED","UNCERTAIN","USER_ACTION_REQUIRED","UNSUPPORTED").contains(checked.status())||checked.status().equals("SUBMITTED")&&(checked.receipt()==null||!checked.receipt().matches("[A-Za-z0-9._:/-]{1,500}")))checked=new ReviewedApplication.Result("UNCERTAIN",null,"The adapter returned no valid confirmation. Automatic retry is disabled.");
                d.setStatus(checked.status());d.setReceipt(checked.receipt());d.setResultMessage(checked.message());
                if(List.of("FAILED","USER_ACTION_REQUIRED","UNSUPPORTED").contains(checked.status())&&report(d)!=null){var previous=report(d);d.setProposedFields(serialize(new FormPreparation("USER_ACTION_REQUIRED",checked.message(),previous.fields(),List.of(checked.message()),previous.schemaHash(),previous.destination(),previous.steps())));d.setPreparedAt(null);}
                if(checked.status().equals("SUBMITTED")){
                    var app=applications.create(d.getJob().getId(),work.user());ApplicationStatus before=app.getStatus();
                    if(List.of(ApplicationStatus.DISCOVERED,ApplicationStatus.SHORTLISTED,ApplicationStatus.REVIEWING,ApplicationStatus.READY_TO_APPLY).contains(before))app.setStatus(ApplicationStatus.APPLIED);
                    app.setSubmissionMethod(d.getCapability());app.setSubmissionReceipt(checked.receipt());applicationRepository.save(app);applicationEvents.save(ApplicationEvent.builder().application(app).fromStatus(before).toStatus(app.getStatus()).notes("Employer submission receipt confirmed via "+d.getCapability()).build());
                }
            }
            d.setActiveTaskId(null);drafts.saveAndFlush(d);event(d);task.setStatus("DONE");tasks.saveAndFlush(task);return null;
        });
    }
    private boolean cancelled(Work work){return tasks.findById(work.id()).map(ApplicationExecutionTask::isCancelled).orElse(true);}
    private void taskProgress(Work work,String status){tx(()->{lockUser(work.user());var d=owned(work.draft(),work.user());if(Objects.equals(d.getActiveTaskId(),work.id())){if(work.action().equals("FILL"))d.setStatus(status);d.setResultMessage("Worker: "+status.toLowerCase(java.util.Locale.ROOT).replace('_',' '));drafts.saveAndFlush(d);var e=new ApplicationPreparationEvent();e.setDraft(d);e.setStatus(status);e.setPayloadHash(d.getVersionHash());e.setAttemptId(d.getAttemptId());events.save(e);}return null;});}
    private void recoverExpiredTasks(){
        for(var expired:tasks.findByStatusInAndLeaseUntilBefore(List.of("QUEUED","RUNNING"),LocalDateTime.now()))tx(()->{
            var task=tasks.findById(expired.getId()).orElseThrow();Long user=task.getDraft().getUser().getId();lockUser(user);var d=owned(task.getDraft().getId(),user);
            if(Objects.equals(d.getActiveTaskId(),task.getId())&&List.of("QUEUED","RUNNING").contains(task.getStatus())){boolean uncertain="SUBMIT".equals(task.getAction())&&"RUNNING".equals(task.getStatus());task.setCancelled(true);task.setStatus("EXPIRED");tasks.saveAndFlush(task);d.setActiveTaskId(null);d.setStatus(uncertain?"UNCERTAIN":"FAILED");d.setResultMessage(uncertain?"The submission worker was interrupted. Confirm the external outcome. Automatic retry is disabled.":"The queued operation expired before execution. No final submission was started. Review before trying again.");drafts.saveAndFlush(d);event(d);}return null;
        });
    }
    private static ResponseStatusException error(int code,String message){return new ResponseStatusException(HttpStatus.valueOf(code),message);}
    public void discard(Long id,ReviewedApplication.Approval request){Long user=current.getCurrentUserId();tx(()->{
        lockUser(user);var d=owned(id,user);checkRevision(d,request.revision());if(!request.approve()||!Objects.equals(request.hash(),d.getVersionHash()))throw error(409,"Confirm the exact saved preparation before deleting it");
        if(d.getActiveTaskId()!=null||List.of("SUBMITTING","SUBMITTED","UNCERTAIN","USER_REPORTED").contains(d.getStatus()))throw error(409,"Active, reported, confirmed or uncertain application evidence cannot be discarded through draft deletion");
        tasks.deleteByDraftId(id);events.deleteByDraftId(id);drafts.delete(d);drafts.flush();return null;
    });}
}
