package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import com.jobassistant.entity.Job;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.*;
import java.net.URI;
import java.time.*;
import java.util.*;

/** Authorized regional search API. Bounded results are not an authoritative complete vacancy inventory. */
@Component
public class JoobleJobSource implements JobSource {
    private final JoobleProperties properties;private final ProviderRequestBudget budget;private final ObjectMapper mapper;private final JobSkillNormalizer skills;private final RestClient client;
    @org.springframework.beans.factory.annotation.Autowired
    public JoobleJobSource(JoobleProperties properties,ProviderRequestBudget budget,ObjectMapper mapper,JobSkillNormalizer skills){this(properties,budget,mapper,skills,JobSourceHttpClient.create());}
    JoobleJobSource(JoobleProperties properties,ProviderRequestBudget budget,ObjectMapper mapper,JobSkillNormalizer skills,RestClient client){this.properties=properties;this.budget=budget;this.mapper=mapper;this.skills=skills;this.client=client;}
    public String getSourceName(){return "jooble";}
    public int maximumObservationAgeDays(){return Math.max(1,Math.min(90,properties.getStaleDays()));}
    public List<Job> fetch(){return fetchResult().jobs();}
    String budgetId(){return "jooble:"+com.jobassistant.service.assistance.ApplicationPreparationService.hash(properties.getApiKey().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    public long requestsUsed(){return properties.getApiKey()==null||properties.getApiKey().isBlank()?0:budget.used(budgetId());}
    public JobSourceFetchResult fetchResult(){
        if(properties.disabledReason()!=null)return new JobSourceFetchResult(List.of(),false,false);
        var queries=properties.getQueries().stream().map(String::trim).filter(q->!q.isBlank()).map(q->q.substring(0,Math.min(120,q.length()))).limit(20).toList();
        Map<String,Job> jobs=new LinkedHashMap<>();boolean complete=true;int successful=0;int[] calls={0};int maximum=Math.max(1,Math.min(20,properties.getMaxRequestsPerRefresh()));int pageSize=Math.max(1,Math.min(100,properties.getPageSize()));
        for(int query=0;query<queries.size()&&calls[0]<maximum;query++){
            String keywords=queries.get((int)Math.floorMod(budget.nextQuery(budgetId()),queries.size()));
            try{
                for(int page=1;page<=Math.max(1,Math.min(5,properties.getMaxPagesPerQuery()))&&calls[0]<maximum;page++){
                    JsonNode response=page(Map.of("keywords",keywords,"location","India","page",String.valueOf(page),"ResultOnPage",pageSize,"companysearch",false),calls,maximum);
                    if(!response.path("jobs").isArray())throw new IllegalStateException("Jooble returned an invalid jobs list");successful++;
                    for(JsonNode row:response.path("jobs")){Job job=parse(row);if(job==null){complete=false;continue;}jobs.put(job.getSourceJobId(),job);}
                    if(response.path("jobs").size()<pageSize||page*(long)pageSize>=response.path("totalCount").asLong(Long.MAX_VALUE))break;
                }
            }catch(RuntimeException failure){if(successful==0){if(failure instanceof SourceFailure safe)throw safe;String detail=Objects.toString(failure.getMessage(),"");throw new SourceFailure(detail.contains("budget")?"RequestBudgetExhausted":detail.contains("cooldown")?"CooldownActive":"InvalidResponse");}complete=false;break;}
        }
        return new JobSourceFetchResult(new ArrayList<>(jobs.values()),complete,true,Set.of(),Math.max(1,Math.min(90,properties.getStaleDays())));
    }
    private JsonNode page(Map<String,Object> body,int[] calls,int maximum){
        for(int attempt=0;attempt<2&&calls[0]<maximum;attempt++){
            budget.reserve(budgetId(),properties.getRequestBudget());calls[0]++;
            try{
                URI uri=org.springframework.web.util.UriComponentsBuilder.fromUriString("https://in.jooble.org/api").pathSegment(properties.getApiKey()).build().encode().toUri();
                return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).exchange((request,response)->{
                    int status=response.getStatusCode().value();
                    if(status==429){Duration delay=response.getHeaders().containsKey(HttpHeaders.RETRY_AFTER)?JobSourceHttpClient.retryDelay(response.getHeaders(),0):Duration.ofMinutes(15);budget.defer(budgetId(),Instant.now().plus(delay));throw new ProviderFailure(status);}
                    if(status<200||status>=300)throw new ProviderFailure(status);
                    byte[] bytes=response.getBody().readNBytes(4_000_001);if(bytes.length>4_000_000)throw new ProviderFailure(413);
                    try{return mapper.readTree(bytes);}catch(Exception invalid){throw new ProviderFailure(422);}
                });
            }catch(ProviderFailure failure){if(failure.status<500||attempt==1)throw new SourceFailure("HTTP "+failure.status);}
            catch(RuntimeException failure){if(attempt==1)throw new SourceFailure("NetworkError");}
            JobSourceHttpClient.pause(JobSourceHttpClient.retryDelay(null,attempt));
        }
        throw new IllegalStateException("Jooble per-refresh request allowance reached");
    }
    private Job parse(JsonNode row){
        String id=row.path("id").asText(""),title=JobText.cleanHtml(row.path("title").asText(""));if(!id.matches("[0-9]{1,30}")||id.equals("0")||title.isBlank())return null;
        String company=JobText.cleanHtml(row.path("company").asText(""));String location=JobText.cleanHtml(row.path("location").asText("Location not supplied"));String type=row.path("type").asText("");String description=JobText.cleanHtml(row.path("snippet").asText(""));String link=row.path("link").asText("");
        try{URI uri=URI.create(link);if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null)link=null;}catch(RuntimeException invalid){link=null;}
        Job job=Job.builder().source("jooble").sourceJobId("india:"+id.substring(0,Math.min(120,id.length()))).title(title.substring(0,Math.min(255,title.length()))).company(company.isBlank()?"Company not supplied":company.substring(0,Math.min(255,company.length()))).location(location.substring(0,Math.min(255,location.length()))).description(description).descriptionSnippet(true).applicationUrl(link).remoteStatus(JobText.remoteStatus(location+" "+type)).employmentType(JobText.employmentType(title,type)).salaryDisplay(row.path("salary").asText("").isBlank()?null:JobText.cleanHtml(row.path("salary").asText("")).substring(0,Math.min(1000,JobText.cleanHtml(row.path("salary").asText("")).length()))).build();
        try{job.setSourceUpdatedAt(OffsetDateTime.parse(row.path("updated").asText()).toLocalDateTime());}catch(RuntimeException absent){try{job.setSourceUpdatedAt(LocalDateTime.parse(row.path("updated").asText()));}catch(RuntimeException ignored){}}
        skills.apply(job,List.of(),title,description);return job;
    }
    private static class ProviderFailure extends RuntimeException{final int status;ProviderFailure(int status){super("Jooble HTTP "+status);this.status=status;}}
    public static class SourceFailure extends RuntimeException{private final String type;SourceFailure(String type){super("Jooble "+type+". Check the regional key, provider allowance and source status.");this.type=type;}public String type(){return type;}}
}
