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

    public record AttachmentView(String name,String contentType,String sha256,int bytes,String preview){}
    public record Review(String employer,String jobTitle,String source,String destination,String name,String email,String phone,
                         AttachmentView resume,String coverLetter,Map<String,String> answers,Long resumeId,Long versionId,Long coverLetterId){}
    public record EventView(String status,String payloadHash,String attemptId,LocalDateTime createdAt){}
    public record Summary(Long id,Long jobId,String status,String capability,LocalDateTime updatedAt){}
    public record View(Long id,Long jobId,Long revision,String hash,String status,boolean approved,String capability,String adapterId,
                       String destination,String receipt,String message,List<String> unresolved,Review review,List<EventView> events){}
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
        if(!Boolean.TRUE.equals(job.getIsActive()))throw error(409,"This posting is no longer available");
        var draft=drafts.findByUserIdAndJobId(user,job.getId()).orElse(null);
        if(draft!=null){draft=owned(draft.getId(),user);checkRevision(draft,input.revision());if(List.of("SUBMITTING","SUBMITTED","UNCERTAIN").contains(draft.getStatus()))throw error(409,"This attempt cannot be edited or retried while its outcome is submitted or uncertain");}
        else{if(input.revision()!=null)throw error(409,"Preparation changed; reload it");draft=new ApplicationDraft();draft.setUser(users.findById(user).orElseThrow());draft.setJob(job);}
        ReviewedApplication snapshot=build(job,user,input);String json=serialize(snapshot);
        draft.setResume(input.resumeId()!=null?resumes.findById(input.resumeId()).orElseThrow():input.versionId()!=null?documents.findByIdAndUserId(input.versionId(),user).orElseThrow().getResume():null);
        draft.setSnapshotJson(json);draft.setVersionHash(hash(json.getBytes(StandardCharsets.UTF_8)));
        draft.setDestinationUrl(snapshot.destination());draft.setCapability(snapshot.capability());draft.setAdapterId(snapshot.adapterId());
        draft.setApproved(false);draft.setApprovalTimestamp(null);draft.setAttemptId(null);draft.setReceipt(null);
        List<String> unresolved=unresolved(snapshot);draft.setUnresolvedFields(serialize(unresolved));draft.setProposedFields("{}");
        draft.setStatus(unresolved.isEmpty()?"AWAITING_REVIEW":"PREPARING");draft.setResultMessage("Saved privately. Review the exact details and attachment before proceeding.");
        draft=drafts.saveAndFlush(draft);applications.create(job.getId(),user);event(draft);return view(draft);
    });}
    public View approve(Long id,ReviewedApplication.Approval approval){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,approval);d.setApproved(true);d.setApprovalTimestamp(LocalDateTime.now());d.setStatus("APPROVED");drafts.saveAndFlush(d);event(d);return view(d);
    });}
    public View handoff(Long id,ReviewedApplication.Approval approval){Long user=current.getCurrentUserId();return tx(()->{
        lockUser(user);var d=owned(id,user);checkApproval(d,approval);
        if(!"EXTERNAL_APPLY".equals(d.getCapability()))throw error(409,"Use the supported reviewed submission action for this method");
        d.setApproved(true);d.setApprovalTimestamp(LocalDateTime.now());d.setStatus("USER_ACTION_REQUIRED");d.setResultMessage("Materials reviewed. Complete the employer form yourself. Submission has not been confirmed.");drafts.saveAndFlush(d);event(d);return view(d);
    });}
    public View submit(Long id,ReviewedApplication.Approval approval){Long user=current.getCurrentUserId();
        // Commit the claim before making any external request. No automatic retries.
        ReviewedApplication snapshot=tx(()->{
            lockUser(user);var d=owned(id,user);checkApproval(d,approval);
            if(!List.of("DIRECT_APPLY","ASSISTED_APPLY").contains(d.getCapability())||!adapters.available(d.getAdapterId(),d.getDestinationUrl()))throw error(409,"This destination has no authorized submission integration");
            var payload=read(d);var capability=adapters.capability(d.getJob());
            if(!Objects.equals(capability.adapterId(),payload.adapterId())||!capability.method().equals(payload.capability()))throw error(409,"Application support changed. Prepare and review again");
            d.setApproved(true);d.setApprovalTimestamp(LocalDateTime.now());d.setAttemptId(UUID.randomUUID().toString());d.setStatus("SUBMITTING");d.setResultMessage("Submission claimed. A receipt is required before marking it submitted.");drafts.saveAndFlush(d);event(d);return payload;
        });
        String attempt=tx(()->owned(id,user).getAttemptId());
        ReviewedApplication.Result outcome;
        try{outcome=adapters.submit(snapshot,attempt);}catch(RuntimeException e){outcome=new ReviewedApplication.Result("UNCERTAIN",null,"Submission could not be confirmed. Automatic retry is disabled.");}
        ReviewedApplication.Result result=outcome;
        return tx(()->{
            lockUser(user);var d=owned(id,user);if(!Objects.equals(attempt,d.getAttemptId())||!"SUBMITTING".equals(d.getStatus()))return view(d);
            d.setStatus(result.status());d.setReceipt(result.receipt());d.setResultMessage(result.message());drafts.saveAndFlush(d);event(d);
            if("SUBMITTED".equals(result.status())&&result.receipt()!=null){
                var app=applications.create(d.getJob().getId(),user);ApplicationStatus before=app.getStatus();
                if(List.of(ApplicationStatus.DISCOVERED,ApplicationStatus.SHORTLISTED,ApplicationStatus.REVIEWING,ApplicationStatus.READY_TO_APPLY).contains(before))app.setStatus(ApplicationStatus.APPLIED);
                app.setSubmissionMethod(d.getCapability());app.setSubmissionReceipt(result.receipt());applicationRepository.save(app);
                applicationEvents.save(ApplicationEvent.builder().application(app).fromStatus(before).toStatus(app.getStatus()).notes("Employer submission receipt confirmed via "+d.getCapability()).build());
            }
            return view(d);
        });
    }
    public ReviewedApplication.Attachment attachment(Long id){Long user=current.getCurrentUserId();return tx(()->{var a=read(owned(id,user)).resume();if(a==null)throw error(404,"No resume attachment selected");return a;});}
    private void checkRevision(ApplicationDraft d,Long revision){if(revision==null||!revision.equals(d.getRevision()))throw error(409,"Preparation changed. Reload the latest revision before editing or approving");}
    private void checkApproval(ApplicationDraft d,ReviewedApplication.Approval approval){
        checkRevision(d,approval.revision());
        if(!approval.approve()||!Objects.equals(approval.hash(),d.getVersionHash()))throw error(409,"Approve the exact reviewed application payload");
        if(!List.of("AWAITING_REVIEW","APPROVED","FAILED","USER_ACTION_REQUIRED","UNSUPPORTED").contains(d.getStatus()))throw error(409,"This application is not available for another submission attempt");
        var snapshot=read(d);if(!unresolved(snapshot).isEmpty())throw error(422,"Complete all required candidate details and select a resume");
        if(!Boolean.TRUE.equals(d.getJob().getIsActive())||!Objects.equals(d.getJob().getApplicationUrl(),snapshot.destination()))throw error(409,"The job or its destination changed. Prepare and review again");
        if(!hash(serialize(snapshot).getBytes(StandardCharsets.UTF_8)).equals(d.getVersionHash()))throw error(409,"The stored payload does not match its approval hash");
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
        return new ReviewedApplication(job.getId(),job.getCompany(),job.getTitle(),job.getSource(),destination,capability.adapterId(),capability.method(),input.name().trim(),input.email().trim(),Objects.toString(input.phone(),"").trim(),attachment,letter,answers,input.resumeId(),input.versionId(),input.coverLetterId());
    }
    private List<String> unresolved(ReviewedApplication s){List<String> fields=new ArrayList<>();if(s.name().isBlank())fields.add("Full name");if(!s.email().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))fields.add("Valid email address");if(s.resume()==null)fields.add("Resume attachment");return fields;}
    private ReviewedApplication read(ApplicationDraft d){try{return mapper.readValue(d.getSnapshotJson(),ReviewedApplication.class);}catch(Exception e){throw error(409,"This older preparation needs to be created again through the reviewed workflow");}}
    private String serialize(Object value){try{return mapper.writeValueAsString(value);}catch(Exception e){throw error(400,"The application payload could not be saved");}}
    public static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException("SHA-256 unavailable");}}
    private void event(ApplicationDraft d){var e=new ApplicationPreparationEvent();e.setDraft(d);e.setStatus(d.getStatus());e.setPayloadHash(d.getVersionHash());e.setAttemptId(d.getAttemptId());events.save(e);}
    private View view(ApplicationDraft d){var s=read(d);var a=s.resume();AttachmentView attachment=a==null?null:new AttachmentView(a.name(),a.contentType(),a.sha256(),a.bytes().length,a.preview());
        var review=new Review(s.employer(),s.jobTitle(),s.source(),s.destination(),s.name(),s.email(),s.phone(),attachment,s.coverLetter(),s.answers(),s.resumeId(),s.versionId(),s.coverLetterId());
        return new View(d.getId(),d.getJob().getId(),d.getRevision(),d.getVersionHash(),d.getStatus(),Boolean.TRUE.equals(d.getApproved()),d.getCapability(),d.getAdapterId(),d.getDestinationUrl(),d.getReceipt(),d.getResultMessage(),unresolved(s),review,events.findByDraftIdOrderByIdAsc(d.getId()).stream().map(e->new EventView(e.getStatus(),e.getPayloadHash(),e.getAttemptId(),e.getCreatedAt())).toList());
    }
    private static ResponseStatusException error(int code,String message){return new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
