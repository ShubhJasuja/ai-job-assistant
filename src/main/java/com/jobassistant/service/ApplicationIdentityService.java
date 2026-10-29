package com.jobassistant.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** Reusable, explicitly reviewed details. No employer-specific screening answer is inferred here. */
@Service @Transactional
public class ApplicationIdentityService {
    public record Input(@NotBlank @Size(max=160) String name,@NotBlank @Email @Size(max=255) String email,
            @Size(max=40) String phone,@Size(max=10) Map<@NotBlank @Size(max=40) String,@Size(max=1000) String> details,
            Long defaultResumeId,Long defaultResumeRevision,@Size(max=50) List<@NotBlank @Size(max=80) String> skills,
            Long revision,@AssertTrue(message="Review and confirm these reusable application details.") boolean confirmed){}
    public record View(String name,String email,String phone,Map<String,String> details,Long defaultResumeId,String defaultResumeTitle,
            Long defaultResumeRevision,String resumeStatus,List<String> skills,Long revision,Instant updatedAt){}
    public record Suggestions(Long resumeId,Long revision,String name,String headline,List<String> skills,String content){}
    private static final Set<String> DETAIL_KEYS=Set.of("given_name","family_name","phone_country","location","linkedin","github","portfolio");
    private final ApplicationIdentityRepository identities;private final ResumeRepository resumes;private final UserRepository users;
    private final CurrentUserService current;private final ObjectMapper json;private final JobSkillNormalizer skills;
    public ApplicationIdentityService(ApplicationIdentityRepository identities,ResumeRepository resumes,UserRepository users,CurrentUserService current,ObjectMapper json,JobSkillNormalizer skills){this.identities=identities;this.resumes=resumes;this.users=users;this.current=current;this.json=json;this.skills=skills;}
    @Transactional(readOnly=true) public View get(){
        var owner=current.getCurrentUser();var identity=identities.findById(owner.getId()).orElse(null);
        return identity==null?new View(owner.getName()==null?"":owner.getName(),owner.getEmail(),"",Map.of(),null,null,null,"NOT_SELECTED",List.of(),null,null):view(identity);
    }
    public View save(Input input){
        Long owner=current.getCurrentUserId();var user=users.findForApplicationCreation(owner).orElseThrow(()->error(404,"Account not found."));
        var identity=identities.findById(owner).orElse(null);
        if(identity!=null&&!Objects.equals(identity.getRevision(),input.revision()))throw error(409,"These application details changed in another session. Reload before saving.");
        if(identity==null&&input.revision()!=null)throw error(409,"These saved details were removed. Reload before saving.");
        if(!input.confirmed())throw error(400,"Review and confirm these reusable details.");
        Map<String,String> details=new TreeMap<>();
        if(input.details()!=null)input.details().forEach((key,value)->{
            if(!DETAIL_KEYS.contains(key))throw error(400,"Unsupported reusable candidate detail.");
            String clean=clean(value);
            if(Set.of("linkedin","github","portfolio").contains(key)&&!clean.isEmpty())try{var uri=java.net.URI.create(clean);if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)throw new IllegalArgumentException();}catch(RuntimeException invalid){throw error(422,"Profile links must be valid HTTPS URLs.");}
            details.put(key,clean);
        });
        Resume resume=input.defaultResumeId()==null?null:ownedResume(input.defaultResumeId(),owner);
        if(resume!=null&&!Objects.equals(resume.getRevision(),input.defaultResumeRevision()))throw error(409,"The selected resume changed. Inspect its current content before confirming.");
        List<String> selected=input.skills()==null?List.of():input.skills().stream().map(ApplicationIdentityService::clean).distinct().toList();
        Set<String> evidenced=resume==null?Set.of():new HashSet<>(suggestedSkills(resume.getContent()));
        if(!evidenced.containsAll(selected))throw error(422,"Choose skills evidenced in the selected resume. Other verified skills can be added in your professional profile.");
        if(identity==null){identity=new ApplicationIdentity();identity.setUser(user);}
        identity.setFullName(clean(input.name()));identity.setEmail(clean(input.email()));identity.setPhone(clean(input.phone()));
        identity.setDetailsJson(write(details));identity.setConfirmedSkillsJson(write(selected));identity.setDefaultResume(resume);
        identity.setDefaultResumeHash(resume==null?null:hash(resume.getContent()));identity.setDefaultResumeRevision(resume==null?null:resume.getRevision());
        return view(identities.saveAndFlush(identity));
    }
    public void clear(){Long owner=current.getCurrentUserId();users.findForApplicationCreation(owner);identities.findById(owner).ifPresent(identities::delete);}
    @Transactional(readOnly=true) public Suggestions suggestions(Long id){
        var resume=ownedResume(id,current.getCurrentUserId());var design=ResumeDesign.parse(resume.getDesignSource());
        return new Suggestions(id,resume.getRevision(),design==null?"":design.fullName(),design==null?"":design.headline(),suggestedSkills(resume.getContent()),resume.getContent());
    }
    private List<String> suggestedSkills(String text){
        return skills.normalize(List.of(),"",text).stream().limit(50).toList();
    }
    /** Only a still-current, user-confirmed resume contributes evidence to matching. */
    @Transactional(readOnly=true) public List<String> matchingSkills(Long owner){
        var identity=identities.findById(owner).orElse(null);
        return identity!=null&&ready(identity)?readSkills(identity.getConfirmedSkillsJson()):List.of();
    }
    private boolean ready(ApplicationIdentity identity){var resume=identity.getDefaultResume();return resume!=null&&resume.getUser().getId().equals(identity.getUserId())&&Objects.equals(identity.getDefaultResumeHash(),hash(resume.getContent()));}
    private View view(ApplicationIdentity identity){
        var resume=identity.getDefaultResume();boolean ready=ready(identity);
        return new View(identity.getFullName(),identity.getEmail(),identity.getPhone(),readDetails(identity.getDetailsJson()),resume==null?null:resume.getId(),resume==null?null:resume.getTitle(),resume==null?null:resume.getRevision(),resume==null?"NOT_SELECTED":ready?"READY":"CHANGED",readSkills(identity.getConfirmedSkillsJson()),identity.getRevision(),identity.getUpdatedAt());
    }
    private Resume ownedResume(Long id,Long owner){return resumes.findById(id).filter(resume->resume.getUser().getId().equals(owner)).orElseThrow(()->error(404,"Resume not found."));}
    private String write(Object value){try{return json.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException("Cannot save application details",e);}}
    private Map<String,String> readDetails(String text){try{return json.readValue(text,new TypeReference<Map<String,String>>(){});}catch(Exception e){throw new IllegalStateException("Cannot read saved application details",e);}}
    private List<String> readSkills(String text){try{return json.readValue(text,new TypeReference<List<String>>(){});}catch(Exception e){throw new IllegalStateException("Cannot read confirmed skills",e);}}
    private static String clean(String text){String clean=Objects.toString(text,"").trim();if(clean.codePoints().anyMatch(c->Character.isISOControl(c)||c>=0xD800&&c<=0xDFFF||c==0xFFFE||c==0xFFFF))throw error(400,"Use single-line application details without invalid or control characters.");return clean;}
    private static String hash(String text){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Objects.toString(text,"").getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
    private static ResponseStatusException error(int code,String message){return new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
