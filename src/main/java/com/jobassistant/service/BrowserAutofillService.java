package com.jobassistant.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import com.jobassistant.service.assistance.ApplicationPreparationService.BrowserCandidate;
import com.jobassistant.service.assistance.ApplicationPreparationService.BrowserAttachment;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

/** Owner-authenticated default snapshots. The browser connection receives no account credential. */
@Service
public class BrowserAutofillService {
    public record Input(@NotBlank @Size(max=2048) String destination,@NotNull @Min(0) Long profileRevision,@NotNull @Min(0) Long resumeRevision,@AssertTrue boolean approved){}
    public record DetailsInput(@NotBlank @Size(max=2048) String destination,@NotNull @Min(0) Long profileRevision,@AssertTrue boolean approved){}
    public record Packet(int schemaVersion,String exportId,Long profileRevision,Long resumeId,Long resumeRevision,String payloadHash,String destination,String employer,String jobTitle,Instant expiresAt,BrowserCandidate candidate,BrowserAttachment resume,String coverLetter,Map<String,String> answers){}
    public record Check(@NotBlank @Size(max=36) String exportId,@NotBlank @Pattern(regexp="[a-f0-9]{64}") String payloadHash,@NotBlank @Size(max=2048) String destination){}
    public record Report(@NotNull @jakarta.validation.Valid Check snapshot,@Min(0) @Max(150) int filledFields,@Min(0) @Max(150) int manualFields){}
    public record History(String id,String destinationHost,String destinationPath,Instant createdAt,String state,Integer filledFields,Integer manualFields){}
    private record Snapshot(Long resumeId,long resumeRevision,long profileRevision,long authVersion,String content,String source,String format,ResumeDesign design,BrowserCandidate candidate){}
    private final CurrentUserService current;private final UserRepository users;private final ApplicationIdentityRepository identities;
    private final BrowserAutofillExportRepository exports;private final ResumeDocumentRenderer renderer;private final ResumePdfService latex;private final ObjectMapper json;private final TransactionTemplate tx;
    @PersistenceContext private EntityManager em;
    @org.springframework.beans.factory.annotation.Autowired private OriginalResumePdf originals;
    public BrowserAutofillService(CurrentUserService current,UserRepository users,ApplicationIdentityRepository identities,BrowserAutofillExportRepository exports,ResumeDocumentRenderer renderer,ResumePdfService latex,ObjectMapper json,org.springframework.transaction.PlatformTransactionManager transactions){this.current=current;this.users=users;this.identities=identities;this.exports=exports;this.renderer=renderer;this.latex=latex;this.json=json;this.tx=new TransactionTemplate(transactions);}
    public Packet prepare(Input input){return prepare(input.destination(),input.profileRevision(),input.resumeRevision(),input.approved(),false);}
    public Packet details(DetailsInput input){return prepare(input.destination(),input.profileRevision(),null,input.approved(),true);}
    private Packet prepare(String rawDestination,Long profileRevision,Long resumeRevision,boolean approved,boolean contactOnly){
        if(!approved)throw error(400,"Review and authorize sharing your selected application details with the extension.");
        String destination=destination(rawDestination);Long owner=current.getCurrentUserId();Snapshot saved=tx.execute(status->read(owner,profileRevision,resumeRevision,contactOnly));
        BrowserAttachment attachment=null;
        if(!contactOnly){
            byte[] bytes="LATEX".equals(saved.format())?latex.export(saved.source(),saved.source(),saved.content()).bytes():saved.design()==null?originals.read(saved.resumeId(),saved.content()):null;
            if(bytes==null)bytes=renderer.pdf(saved.content(),saved.design());
            attachment=new BrowserAttachment("resume.pdf","application/pdf",Base64.getEncoder().encodeToString(bytes),hash(bytes));
        }
        String id=UUID.randomUUID().toString();Instant expires=Instant.now().plusSeconds(1800);int schema=contactOnly?3:2;
        var draft=new Packet(schema,id,saved.profileRevision(),saved.resumeId(),contactOnly?null:saved.resumeRevision(),"",destination,java.net.URI.create(destination).getHost(),"Employer application",expires,saved.candidate(),attachment,null,Map.of());
        String payloadHash;try{payloadHash=hash(json.writeValueAsBytes(draft));}catch(Exception failure){throw new IllegalStateException("Could not prepare the selected application details.");}
        tx.executeWithoutResult(status->{Snapshot latest=read(owner,profileRevision,resumeRevision,contactOnly);if(saved.authVersion()!=latest.authVersion()||!Objects.equals(saved.resumeId(),latest.resumeId()))throw error(409,"Your account or default resume changed. Reconnect and review the latest details.");
            var audit=new BrowserAutofillExport();audit.setId(id);audit.setUser(users.getReferenceById(owner));audit.setContactOnly(contactOnly);audit.setResume(saved.resumeId()==null?null:em.getReference(Resume.class,saved.resumeId()));audit.setProfileRevision(saved.profileRevision());audit.setResumeRevision(saved.resumeRevision());audit.setPayloadHash(payloadHash);audit.setDestinationHash(hash(destination.getBytes(StandardCharsets.UTF_8)));audit.setDestinationHost(java.net.URI.create(destination).getHost());audit.setDestinationPath(java.net.URI.create(destination).getRawPath());audit.setCreatedAt(Instant.now());audit.setExpiresAt(expires);exports.saveAndFlush(audit);});
        return new Packet(schema,id,saved.profileRevision(),saved.resumeId(),contactOnly?null:saved.resumeRevision(),payloadHash,destination,draft.employer(),draft.jobTitle(),expires,saved.candidate(),attachment,null,Map.of());
    }
    public void check(Check input){Long owner=current.getCurrentUserId();tx.executeWithoutResult(status->checked(owner,input));}
    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    public List<History> history(){return exports.findByUserIdOrderByCreatedAtDesc(current.getCurrentUserId(),org.springframework.data.domain.PageRequest.of(0,20)).stream().map(item->new History(item.getId(),item.getDestinationHost(),item.getDestinationPath(),item.getCreatedAt(),item.getReportedAt()==null?"SNAPSHOT_PREPARED":"BROWSER_REPORTED",item.getReportedFilledFields(),item.getReportedManualFields())).toList();}
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.scheduling.annotation.Scheduled(initialDelay=3600000,fixedDelay=86400000)
    public void cleanup(){exports.prune(Instant.now().minus(Duration.ofDays(30)));}
    public void report(Report input){Long owner=current.getCurrentUserId();tx.executeWithoutResult(status->{var audit=checked(owner,input.snapshot());if(audit.getReportedAt()!=null)throw error(409,"This fill result was already recorded.");audit.setReportedAt(Instant.now());audit.setReportedFilledFields(input.filledFields());audit.setReportedManualFields(input.manualFields());});}
    private BrowserAutofillExport checked(Long owner,Check input){
        // Match the account-lock order used by preparation, profile updates and deletion.
        users.findForApplicationCreation(owner).orElseThrow(()->error(404,"Account not found."));var audit=exports.owned(input.exportId(),owner).orElseThrow(()->error(404,"Autofill snapshot not found."));em.refresh(audit);
        if(!audit.getExpiresAt().isAfter(Instant.now())||!audit.getPayloadHash().equals(input.payloadHash())||!audit.getDestinationHash().equals(hash(destination(input.destination()).getBytes(StandardCharsets.UTF_8))))throw error(409,"This autofill snapshot expired or changed. Request the latest details.");
        if(audit.getReportedAt()!=null)throw error(409,"This autofill snapshot was already used. Request a fresh snapshot before another fill.");
        var saved=read(owner,audit.getProfileRevision(),audit.getResumeRevision(),audit.isContactOnly());if(!audit.isContactOnly()&&(audit.getResume()==null||!audit.getResume().getId().equals(saved.resumeId())))throw error(409,"Your default resume changed. Review the latest details.");return audit;
    }
    private Snapshot read(Long owner,Long profileRevision,Long resumeRevision,boolean contactOnly){
        var user=users.findForApplicationCreation(owner).orElseThrow(()->error(404,"Account not found."));em.refresh(user);
        var identity=identities.findById(owner).orElseThrow(()->error(422,"Confirm your application details in Profile first."));em.refresh(identity);
        if(!Objects.equals(identity.getRevision(),profileRevision))throw error(409,"Your application details changed. Review the latest details in Pathwise.");
        Map<String,String> details;try{details=json.readValue(identity.getDetailsJson(),new TypeReference<Map<String,String>>(){});}catch(Exception invalid){throw new IllegalStateException("Cannot read confirmed application details.");}
        var candidate=new BrowserCandidate(identity.getFullName(),identity.getEmail(),identity.getPhone(),Map.copyOf(details));
        if(contactOnly)return new Snapshot(null,0,identity.getRevision(),user.getAuthVersion(),null,null,null,null,candidate);
        var resume=identity.getDefaultResume();if(resume==null)throw error(422,"Choose and confirm a default resume in Profile first.");try{em.refresh(resume,LockModeType.PESSIMISTIC_READ);}catch(OptimisticLockException changed){throw error(409,"The selected resume changed while preparing autofill. Review the latest version.");}
        if(!resume.getUser().getId().equals(owner)||!Objects.equals(resume.getRevision(),resumeRevision)||!Objects.equals(identity.getDefaultResumeHash(),hash(resume.getContent().getBytes(StandardCharsets.UTF_8))))throw error(409,"Your default resume changed. Review and confirm it in Profile before filling.");
        return new Snapshot(resume.getId(),resume.getRevision(),identity.getRevision(),user.getAuthVersion(),resume.getContent(),resume.getLatexSource(),resume.getFormat(),ResumeDesign.parse(resume.getDesignSource()),candidate);
    }
    static String destination(String raw){
        try{var uri=java.net.URI.create(raw);String host=Objects.toString(uri.getHost(),"").toLowerCase(Locale.ROOT),path=Objects.toString(uri.getRawPath(),"");
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getUserInfo()!=null||uri.getPort()!=-1&&uri.getPort()!=443)throw new IllegalArgumentException();
            boolean greenhouse=Set.of("job-boards.greenhouse.io","boards.greenhouse.io").contains(host)&&path.matches("/[a-zA-Z0-9_-]+/jobs/[0-9]+/?");
            boolean lever=host.equals("jobs.lever.co")&&path.matches("/[a-zA-Z0-9_-]+/[a-fA-F0-9-]{36}(?:/apply)?/?");
            if((!greenhouse&&!lever)||path.length()>1200)throw new IllegalArgumentException();
            var query=new ArrayList<Map.Entry<String,String>>();
            if(uri.getRawQuery()!=null&&!uri.getRawQuery().isEmpty())for(String part:uri.getRawQuery().split("&")){if(part.isEmpty())continue;String[] pair=part.split("=",2);String key=java.net.URLDecoder.decode(pair[0],StandardCharsets.UTF_8);if(key.startsWith("utm_")||Set.of("gh_src","lever-source").contains(key))continue;query.add(Map.entry(key,pair.length==1?"":java.net.URLDecoder.decode(pair[1],StandardCharsets.UTF_8)));}
            query.sort(Map.Entry.comparingByKey());String parameters=query.stream().map(pair->java.net.URLEncoder.encode(pair.getKey(),StandardCharsets.UTF_8)+"="+java.net.URLEncoder.encode(pair.getValue(),StandardCharsets.UTF_8)).collect(java.util.stream.Collectors.joining("&"));
            String canonical="https://"+host+path.replaceAll("/$","")+(parameters.isEmpty()?"":"?"+parameters);if(canonical.length()>2048)throw new IllegalArgumentException();return canonical;
        }catch(Exception invalid){throw error(422,"Open a supported hosted Greenhouse or Lever job application. Other pages require manual completion.");}
    }
    private static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception impossible){throw new IllegalStateException(impossible);}}
    private static ResponseStatusException error(int code,String message){return new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
