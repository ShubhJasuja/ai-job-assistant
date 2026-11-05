package com.jobassistant.service;
import com.jobassistant.entity.Job;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;

public record JobFeedFilters(String source,String arrangement,String experience,String capability,String sort,String pay) {
    public JobFeedFilters(String source,String arrangement,String experience,String capability,String sort){this(source,arrangement,experience,capability,sort,null);}
    public JobFeedFilters(String source,String arrangement,String experience,String capability){this(source,arrangement,experience,capability,"RECENT");}
    public boolean relevance(){if(sort!=null&&!List.of("RECENT","RELEVANCE").contains(sort))throw invalid();return "RELEVANCE".equals(sort);}
    public static final JobFeedFilters EMPTY=new JobFeedFilters(null,null,null,null);
    public static jakarta.persistence.criteria.Predicate openPosting(jakarta.persistence.criteria.Root<Job> root,
            jakarta.persistence.criteria.CriteriaBuilder builder) {
        var deadline = root.<java.time.LocalDate>get("deadline");
        return builder.and(builder.isTrue(root.get("isActive")),
            builder.or(builder.isNull(deadline), builder.greaterThanOrEqualTo(deadline, java.time.LocalDate.now(java.time.ZoneOffset.UTC))));
    }
    public Specification<Job> specification(){return specification(null);}
    public Specification<Job> specification(com.jobassistant.service.assistance.ApplicationAdapterRegistry adapters){return (root,query,b)->{
        List<jakarta.persistence.criteria.Predicate> p=new ArrayList<>();
        if(pay!=null&&!pay.isBlank()){
            if(!List.of("DISCLOSED","INTERNSHIP_WITH_PAY").contains(pay))throw invalid();
            p.add(b.and(b.isNotNull(root.get("salaryDisplay")),b.notEqual(b.trim(root.get("salaryDisplay")),"")));
            if("INTERNSHIP_WITH_PAY".equals(pay))p.add(b.or(b.equal(b.upper(root.get("employmentType")),"INTERNSHIP"),b.equal(b.upper(root.get("employmentType")),"INTERN")));
        }
        if(source!=null&&!source.isBlank()){
            if(!source.matches("[a-z0-9_-]{1,80}"))throw invalid();
            var origins=query.subquery(Long.class);var origin=origins.from(com.jobassistant.entity.JobOrigin.class);origins.select(origin.get("id")).where(b.equal(origin.get("job"),root),b.equal(origin.get("source"),source),b.isTrue(origin.get("available")));
            var any=query.subquery(Long.class);var a=any.from(com.jobassistant.entity.JobOrigin.class);any.select(a.get("id")).where(b.equal(a.get("job"),root));
            p.add(b.or(b.exists(origins),b.and(b.equal(root.get("source"),source),b.not(b.exists(any)))));
        }
        if(arrangement!=null&&!arrangement.isBlank())try{p.add(b.equal(root.get("remoteStatus"),com.jobassistant.enums.RemoteStatus.valueOf(arrangement)));}catch(IllegalArgumentException e){throw invalid();}
        if(experience!=null&&!experience.isBlank()){
            if(!List.of("ENTRY_LEVEL","MID_LEVEL","SENIOR","UNKNOWN").contains(experience))throw invalid();
            p.add(experience.equals("UNKNOWN")?b.isNull(root.get("experienceLevel")):b.equal(root.get("experienceLevel"),experience));
        }
        if(capability!=null&&!capability.isBlank()){
            if(!List.of("EXTERNAL_APPLY","DIRECT_APPLY","ASSISTED_APPLY","MANUAL_COMPLETION_REQUIRED","UNAVAILABLE").contains(capability))throw invalid();
            var available=b.and(openPosting(root,b),b.isNotNull(root.get("applicationUrl")),b.notEqual(root.get("applicationUrl"),""));
            var supported=adapters==null?b.disjunction():adapters.supported(java.util.Set.of("DIRECT_APPLY","ASSISTED_APPLY")).toPredicate(root,query,b);
            p.add(capability.equals("EXTERNAL_APPLY")?b.and(available,b.not(supported)):capability.equals("UNAVAILABLE")?b.not(available):adapters==null?b.disjunction():adapters.supported(java.util.Set.of(capability)).toPredicate(root,query,b));
        }
        return b.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
    };}
    private static ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported job filter");}
}
