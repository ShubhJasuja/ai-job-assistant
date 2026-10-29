package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import com.jobassistant.entity.Job;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.time.*;
import java.util.*;

/** Documented public per-company board feed; never a whole-ATS search. */
@Component
public class AshbyJobSource implements JobSource {
    private final JobSourceProperties properties;
    private final JobSkillNormalizer skills;
    private final ObjectMapper mapper;
    private final JobSourceHealthRegistry health;
    private final RestClient client;
    @org.springframework.beans.factory.annotation.Autowired
    public AshbyJobSource(JobSourceProperties properties,JobSkillNormalizer skills,ObjectMapper mapper,JobSourceHealthRegistry health){this(properties,skills,mapper,health,JobSourceHttpClient.create());}
    AshbyJobSource(JobSourceProperties properties,JobSkillNormalizer skills,ObjectMapper mapper,JobSourceHealthRegistry health,RestClient client){this.properties=properties;this.skills=skills;this.mapper=mapper;this.health=health;this.client=client;}
    public String getSourceName(){return "ashby";}
    public List<Job> fetch(){return fetchResult().jobs();}
    public JobSourceFetchResult fetchResult(){
        List<Job> retained=new ArrayList<>();return scan(retained::addAll,retained);
    }
    public JobSourceFetchResult fetchIncrementally(java.util.function.Consumer<List<Job>> sink){return scan(sink,List.of());}
    private JobSourceFetchResult scan(java.util.function.Consumer<List<Job>> sink,List<Job> retained){
        Set<String> completed=new HashSet<>();
        for(String config:properties.getAshbyBoards()){
            List<Job> jobs=new ArrayList<>();
            String[] parts=config.split("=",2);String board=parts[0].trim();String company=parts.length==2?parts[1].trim():board;
            if(!board.matches("[A-Za-z0-9_-]{1,100}")||company.isBlank())continue;
            try{
                JsonNode root=mapper.readTree(JobSourceHttpClient.get(client,java.net.URI.create("https://api.ashbyhq.com/posting-api/job-board/"+board+"?includeCompensation=true")));
                if(!root.path("jobs").isArray())throw new IllegalStateException("Invalid postings list");
                boolean valid=true;
                for(JsonNode listing:root.path("jobs")){
                    if(listing.has("isListed")&&!listing.path("isListed").asBoolean())continue;
                    if(listing.path("id").asText().isBlank()||listing.path("title").asText().isBlank()){valid=false;continue;}
                    String location=listing.path("location").asText("Location unspecified");
                    String description=JobText.cleanHtml(listing.path("descriptionPlain").asText(listing.path("descriptionHtml").asText("")));
                    Job job=Job.builder().source("ashby").sourceJobId(board+":"+listing.path("id").asText()).company(company).title(listing.path("title").asText()).location(location)
                        .description(description).countryCode(JobLocations.countryOf(listing.path("address").path("postalAddress").path("addressCountry").asText(""),location)).applicationUrl(listing.path("applyUrl").asText(listing.path("jobUrl").asText("")))
                        .remoteStatus(JobText.remoteStatus(listing.path("workplaceType").asText()+" "+location))
                        .employmentType(employment(listing.path("employmentType").asText())).salaryDisplay(JobCompensation.ashby(listing)).build();
                    JobPublication.apply(job,listing.path("publishedAt").asText());
                    if(job.getSalaryDisplay()==null)job.setSalaryDisplay(JobCompensation.description(description));
                    skills.apply(job,List.of(),job.getTitle(),description);jobs.add(job);
                }
                if(valid){completed.add(board);health.recordSuccess("ashby:"+board);}else health.recordIncomplete("ashby:"+board);
            }catch(Exception e){health.recordFailure("ashby:"+board,e instanceof org.springframework.web.client.RestClientResponseException r?"HTTP "+r.getStatusCode().value():e.getClass().getSimpleName());}
            sink.accept(jobs);
        }
        return new JobSourceFetchResult(retained,!properties.getAshbyBoards().isEmpty()&&completed.size()==properties.getAshbyBoards().size(),!properties.getAshbyBoards().isEmpty(),completed);
    }
    private String employment(String value){return switch(value.toLowerCase(Locale.ROOT)){case "fulltime"->"FULL_TIME";case "parttime"->"PART_TIME";case "intern"->"INTERNSHIP";case "contract"->"CONTRACT";default->null;};}
    private String salary(JsonNode listing){String value=listing.path("compensation").path("compensationTierSummary").asText("");return value.isBlank()?null:value.substring(0,Math.min(1000,value.length()));}
}
