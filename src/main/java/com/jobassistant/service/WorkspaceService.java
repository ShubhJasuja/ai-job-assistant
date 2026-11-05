package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

@Service @Transactional
public class WorkspaceService {
    private final WorkspaceItemRepository items;
    private final CurrentUserService current;
    private final ResumeRepository resumes;
    private final JobRepository jobs;
    private final CandidateProfileRepository profiles;
    private final com.fasterxml.jackson.databind.ObjectMapper searchJson=new com.fasterxml.jackson.databind.ObjectMapper();
    @org.springframework.beans.factory.annotation.Autowired private UserRepository userLocks;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    public WorkspaceService(WorkspaceItemRepository items, CurrentUserService current, ResumeRepository resumes,
                            JobRepository jobs, CandidateProfileRepository profiles) {
        this.items=items; this.current=current; this.resumes=resumes; this.jobs=jobs; this.profiles=profiles;
    }
    public record ItemRequest(@NotNull WorkspaceItem.Kind kind, @NotBlank @Size(max=255) String title,
            @NotNull @Size(max=100000) String content, Long jobId, Long resumeId, LocalDate dueDate, @Size(max=30000) String jobDescription, @Size(max=100000) String expectedOriginalContent, Long expectedRevision) {
        public ItemRequest(WorkspaceItem.Kind kind, String title, String content, Long jobId, Long resumeId, LocalDate dueDate) { this(kind,title,content,jobId,resumeId,dueDate,null,null,null); }
    }
    public record ItemResponse(Long id, WorkspaceItem.Kind kind, String title, String content, Long jobId,
            String jobTitle, Long resumeId, LocalDate dueDate, boolean reviewed, LocalDateTime updatedAt, String originalContent, String jobDescription, Long revision, String latexSource, ResumeReview.Analysis analysis) {}
    public record ProfileRequest(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=255) String headline,
            @Size(max=5000) String summary, @Size(max=255) String preferredRoles,
            @Size(max=255) String preferredLocations, Boolean remotePreference,
            @Min(0) @Max(60) Integer experienceYears, @Size(max=50) List<@NotBlank @Size(max=80) String> skills) {}
    public record ProfileResponse(String name, String email, String headline, String summary, String preferredRoles,
            String preferredLocations, Boolean remotePreference, Integer experienceYears, List<String> skills) {}
    @Transactional(readOnly=true)
    public List<ItemResponse> list() { return items.findByUserIdOrderByUpdatedAtDesc(current.getCurrentUserId()).stream().map(this::response).toList(); }
    public ItemResponse save(Long id, ItemRequest request) {
        return save(id, request, null);
    }

    @Transactional(readOnly=true)
    public Optional<ItemResponse> generatedDraft(String generationKey) {
        return items.findFirstByUserIdAndGenerationKeyOrderByIdDesc(current.getCurrentUserId(), generationKey).map(this::response);
    }

    public ItemResponse saveGeneratedDraft(ItemRequest request, String generationKey) {
        userLocks.findForApplicationCreation(current.getCurrentUserId()).orElseThrow(this::notFound);
        return generatedDraft(generationKey).orElseGet(() -> save(null, request, generationKey));
    }

    private ItemResponse save(Long id, ItemRequest request, String generationKey) {
        if(request.kind()==WorkspaceItem.Kind.SAVED_SEARCH){SavedJobSearch.read(searchJson,request.content());if(userLocks!=null)userLocks.findForApplicationCreation(current.getCurrentUserId());if(id==null&&items.countByUserIdAndKind(current.getCurrentUserId(),WorkspaceItem.Kind.SAVED_SEARCH)>=100)throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"You can retain up to 100 saved searches. Remove an unused search before adding another.");}
        User user=current.getCurrentUser();
        WorkspaceItem item=id==null ? new WorkspaceItem() : owned(id, user.getId());
        if(id!=null && item.getKind()!=request.kind()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Document type cannot change");
        if(id!=null && item.getKind()==WorkspaceItem.Kind.RESUME_VERSION && !Objects.equals(request.resumeId(),item.getResume()==null?null:item.getResume().getId()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A version must keep its original base resume.");
        if(id!=null && item.getKind()==WorkspaceItem.Kind.RESUME_VERSION && !Objects.equals(item.getRevision(),request.expectedRevision()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"This version changed in another session. Reopen it before saving.");
        if(id!=null && item.getKind()==WorkspaceItem.Kind.INTERVIEW && !Objects.equals(item.getRevision(),request.expectedRevision()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"This answer changed in another session. Your edits are still here; save a new answer to preserve both versions.");
        item.setUser(user); item.setKind(request.kind()); item.setTitle(request.title().trim()); item.setContent(request.content());
        item.setJob(request.jobId()==null ? null : jobs.findById(request.jobId()).orElseThrow(this::notFound));
        item.setResume(request.resumeId()==null ? null : resumes.findById(request.resumeId())
                .filter(r -> r.getUser().getId().equals(user.getId())).orElseThrow(this::notFound));
        if(request.kind()==WorkspaceItem.Kind.RESUME_VERSION && item.getResume()==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose a base resume");
        if(id==null && item.getKind()==WorkspaceItem.Kind.RESUME_VERSION) {
            if (generationKey != null) {
                entityManager.refresh(item.getResume(), jakarta.persistence.LockModeType.PESSIMISTIC_READ);
                if (!Objects.equals(request.expectedRevision(), item.getResume().getRevision()))
                    throw new ResponseStatusException(HttpStatus.CONFLICT,"The original resume changed. Generate a new draft from the latest original.");
                item.setGenerationKey(generationKey);
            }
            if(request.expectedOriginalContent()!=null && !Objects.equals(request.expectedOriginalContent(),item.getResume().getContent()))
                throw new ResponseStatusException(HttpStatus.CONFLICT,"The original resume changed. Generate a new draft from the latest original.");
            item.setOriginalContent(item.getResume().getContent());
            item.setOriginalLatexSource(item.getResume().getLatexSource());
            item.setOriginalDesignSource(item.getResume().getDesignSource());
        }
        if(id!=null && item.getKind()==WorkspaceItem.Kind.RESUME_VERSION && !Objects.equals(item.getOriginalContent(),request.expectedOriginalContent()) && request.expectedOriginalContent()!=null)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"The original snapshot cannot change.");
        item.setJobDescription(request.jobDescription());
        if(request.kind()==WorkspaceItem.Kind.RESUME_VERSION && request.content().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Resume version cannot be empty");
        if(item.getKind()==WorkspaceItem.Kind.RESUME_VERSION && item.getOriginalLatexSource()!=null)
            item.setLatexSource(LatexTemplate.apply(item.getOriginalLatexSource(),item.getOriginalContent(),item.getContent()));
        item.setDueDate(request.dueDate()); item.setReviewed(false);
        return response(items.saveAndFlush(item));
    }
    public ItemResponse approve(Long id, String content) { return approve(id,content,null); }
    public ItemResponse approve(Long id, String content, Long revision) {
        WorkspaceItem item=owned(id,current.getCurrentUserId());
        if(item.getKind()==WorkspaceItem.Kind.RESUME_VERSION && !Objects.equals(revision,item.getRevision())) throw new ResponseStatusException(HttpStatus.CONFLICT,"This version changed. Reopen and review the latest version.");
        if(!Objects.equals(content,item.getContent())) throw new ResponseStatusException(HttpStatus.CONFLICT,"The draft changed. Review its latest content.");
        item.setReviewed(true); return response(items.saveAndFlush(item));
    }
    public void delete(Long id) { Long user=current.getCurrentUserId();if(userLocks!=null)userLocks.findForApplicationCreation(user);var item=owned(id,user);if(item.getKind()==WorkspaceItem.Kind.RESUME_VERSION){item.setDeletedAt(LocalDateTime.now());items.saveAndFlush(item);}else items.delete(item); }
    public List<ItemResponse> trash(){return items.deletedVersions(current.getCurrentUserId()).stream().map(this::response).toList();}
    public ItemResponse restore(Long id){Long user=current.getCurrentUserId();userLocks.findForApplicationCreation(user);if(items.restoreVersion(id,user)!=1)throw notFound();return response(owned(id,user));}
    @Transactional(readOnly=true)
    public ProfileResponse profile() { return profileResponse(profiles.findByUserId(current.getCurrentUserId()).orElseThrow(this::notFound)); }
    public ProfileResponse profile(ProfileRequest request) {
        CandidateProfile p=profiles.findByUserId(current.getCurrentUserId()).orElseThrow(this::notFound);
        p.getUser().setName(request.name().trim()); p.setHeadline(request.headline().trim()); p.setSummary(request.summary());
        p.setPreferredRoles(request.preferredRoles()); p.setPreferredLocations(request.preferredLocations());
        p.setRemotePreference(request.remotePreference()); p.setExperienceYears(request.experienceYears());
        p.getSkills().clear();
        if(request.skills()!=null) request.skills().stream().map(String::trim).distinct().forEach(name -> p.getSkills().add(Skill.builder().profile(p).name(name).build()));
        return profileResponse(profiles.save(p));
    }
    private ProfileResponse profileResponse(CandidateProfile p) { return new ProfileResponse(p.getUser().getName(),p.getUser().getEmail(),p.getHeadline(),p.getSummary(),p.getPreferredRoles(),p.getPreferredLocations(),p.getRemotePreference(),p.getExperienceYears(),p.getSkills().stream().map(Skill::getName).toList()); }
    private WorkspaceItem owned(Long id,Long userId) { return items.findByIdAndUserId(id,userId).orElseThrow(this::notFound); }
    private ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"Workspace resource not found"); }
    private ItemResponse response(WorkspaceItem i) { return new ItemResponse(i.getId(),i.getKind(),i.getTitle(),i.getContent(),i.getJob()==null?null:i.getJob().getId(),i.getJob()==null?null:i.getJob().getTitle(),i.getResume()==null?null:i.getResume().getId(),i.getDueDate(),i.isReviewed(),i.getUpdatedAt(),i.getOriginalContent(),i.getJobDescription(),i.getRevision(),i.getLatexSource(),i.getKind()==WorkspaceItem.Kind.RESUME_VERSION?ResumeReview.compare(i.getOriginalContent(),i.getContent(),i.getJobDescription()):null); }
}
