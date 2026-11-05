package com.jobassistant.service.assistance;
import com.jobassistant.entity.Job;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.core.env.Environment;
import java.net.URI;
import java.util.*;

@Component
public class ApplicationAdapterRegistry {
    public record Target(ApplicationAssistanceProperties.Target config,SafeEmployerHttp http){}
    public record Capability(String method,String adapterId,String explanation){}
    private final Map<String,Target> targets=new LinkedHashMap<>();private final ObjectMapper mapper;private final boolean browserEnabled;
    public ApplicationAdapterRegistry(ApplicationAssistanceProperties properties,Environment environment,ObjectMapper mapper){
        this.mapper=mapper;
        browserEnabled=properties.isBrowserWorkerEnabled();
        if(!properties.isEnabled())return;
        boolean fixture=environment.matchesProfiles("test")&&!environment.matchesProfiles("prod");
        for(var config:properties.getTargets()){
            if(config.getId()==null||!config.getId().matches("[a-zA-Z0-9_-]{1,100}")||config.getSource()==null||config.getAuthorizationReference()==null||config.getAuthorizationReference().isBlank()||!List.of("DIRECT_APPLY","ASSISTED_APPLY").contains(config.getMode()))throw new IllegalArgumentException("Application adapter requires an id, source, mode and authorization reference");
            if(targets.putIfAbsent(config.getId(),new Target(config,new SafeEmployerHttp(config.getOrigin(),config.getPathPrefix(),fixture)))!=null)throw new IllegalArgumentException("Duplicate application adapter id");
        }
    }
    public Capability capability(Job job){
        if(!job.isOpen()||job.getApplicationUrl()==null||job.getApplicationUrl().isBlank())return new Capability("UNAVAILABLE",null,"The posting is unavailable in the current catalog or has no supported destination. Check the original source for its current status.");
        for(var target:targets.values())try{
            var c=target.config();if(c.getSource().equals(job.getSource())&&job.getSourceJobId().startsWith(c.getSourceJobPrefix())){target.http().validate(URI.create(job.getApplicationUrl()));if(c.getMode().equals("ASSISTED_APPLY")&&!browserEnabled)return new Capability("EXTERNAL_APPLY",null,"The permitted browser worker is disabled. Prepare your materials and complete the employer form manually.");return new Capability(c.getMode(),c.getId(),"Authorized employer integration. The exact application requires your review and approval.");}
        }catch(RuntimeException ignored){}
        try{var uri=URI.create(job.getApplicationUrl());if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null)return new Capability("UNAVAILABLE",null,"This posting does not have a supported secure application destination.");}catch(RuntimeException e){return new Capability("UNAVAILABLE",null,"The application destination is invalid.");}
        return new Capability("EXTERNAL_APPLY",null,"jooble".equals(job.getSource())?"Prepare and review your materials here, then open the original Jooble listing and follow its application instructions.":"Prepare and review your materials here; complete submission on the employer's website.");
    }
    public org.springframework.data.jpa.domain.Specification<Job> supported(java.util.Set<String> methods){return (root,query,b)->{
        var predicates=new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
        for(var target:targets.values())if(methods.contains(target.config().getMode())){
            if(target.config().getMode().equals("ASSISTED_APPLY")&&!browserEnabled)continue;
            var c=target.config();String prefix=c.getSourceJobPrefix().replace("\\","\\\\").replace("%","\\%").replace("_","\\_");
            String url=c.getOrigin().replaceAll("/$","")+c.getPathPrefix();
            predicates.add(b.and(com.jobassistant.service.JobFeedFilters.openPosting(root,b),b.equal(root.get("source"),c.getSource()),b.like(root.get("sourceJobId"),prefix+"%",'\\'),b.like(root.get("applicationUrl"),url+"%")));
        }
        return b.or(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
    };}
    public boolean available(String id,String destination){var target=targets.get(id);if(target==null)return false;try{target.http().validate(URI.create(destination));return true;}catch(RuntimeException e){return false;}}
    public Target workerTarget(ReviewedApplication application){var target=targets.get(application.adapterId());if(target==null||!target.config().getMode().equals(application.capability())||!available(application.adapterId(),application.destination()))throw new SecurityException("The authorized application workflow is unavailable");return target;}
    public ReviewedApplication.Result submit(ReviewedApplication application,String attemptId){
        var target=targets.get(application.adapterId());if(target==null)return new ReviewedApplication.Result("UNSUPPORTED",null,"This employer has no authorized submission adapter.");
        if(!target.config().getMode().equals(application.capability())||!available(application.adapterId(),application.destination()))return new ReviewedApplication.Result("UNSUPPORTED",null,"The approved integration no longer matches this destination.");
        if(application.capability().equals("ASSISTED_APPLY"))throw new IllegalStateException("Browser submissions require a queued, reviewed form and an isolated worker");
        try{
            Map<String,String> headers=new HashMap<>();headers.put("Idempotency-Key",attemptId);
            if(target.config().getBearerToken()!=null&&!target.config().getBearerToken().isBlank())headers.put("Authorization","Bearer "+target.config().getBearerToken());
            var response=target.http().execute("POST",URI.create(application.destination()),mapper.writeValueAsBytes(application),"application/json",headers);
            var result=mapper.readTree(response.body());String receipt=result.path("receipt").asText("");
            if(response.status()>=200&&response.status()<300&&result.path("status").asText().equals("submitted")&&receipt.matches("[A-Za-z0-9._:/-]{1,500}"))return new ReviewedApplication.Result("SUBMITTED",receipt,"Employer receipt confirmed.");
            if(response.status()>=400&&response.status()<500&&response.status()!=409)return new ReviewedApplication.Result("FAILED",null,"Employer rejected the request. Review it before making another attempt.");
            return new ReviewedApplication.Result("UNCERTAIN",null,"No definitive submission receipt. Do not retry until the employer confirms the outcome.");
        }catch(Exception e){return new ReviewedApplication.Result("UNCERTAIN",null,"Submission outcome could not be confirmed. Automatic retry is disabled.");}
    }
}
