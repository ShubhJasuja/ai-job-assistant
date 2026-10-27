package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.Job;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import java.time.*;
import java.util.*;

/** Optional pay details: bounded requests, no retries, bounded cache, and no inventory side effects. */
@Component
public class GreenhousePayEnrichment {
    private record Entry(String pay,Instant expires,boolean observed,LocalDateTime sourceUpdated) {}
    private final LinkedHashMap<String,Entry> cache=new LinkedHashMap<>();
    private final RestClient client;
    private final ObjectMapper mapper;
    private final JobSourceProperties properties;
    private final Clock clock;
    private int cursor;
    private Instant cooldown=Instant.MIN;
    @org.springframework.beans.factory.annotation.Autowired
    public GreenhousePayEnrichment(ObjectMapper mapper,JobSourceProperties properties){
        this(mapper,properties,client(),Clock.systemUTC());
    }
    GreenhousePayEnrichment(ObjectMapper mapper,JobSourceProperties properties,RestClient client,Clock clock){this.mapper=mapper;this.properties=properties;this.client=client;this.clock=clock;}
    private static RestClient client(){var factory=new JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(java.net.http.HttpClient.Redirect.NEVER).build());factory.setReadTimeout(Duration.ofSeconds(5));return RestClient.builder().requestFactory(factory).build();}
    public synchronized void enrich(List<Job> jobs){
        var ordered=jobs.stream().sorted(Comparator.comparing(Job::getSourceJobId)).toList();
        Instant now=clock.instant();
        for(Job job:ordered){Entry entry=cache.get(job.getSourceJobId());if(job.getSalaryDisplay()==null&&entry!=null&&entry.observed&&entry.expires.isAfter(now)&&Objects.equals(entry.sourceUpdated,job.getSourceUpdatedAt())){job.setSalaryDisplay(entry.pay);job.setCompensationChecked(true);}}
        int budget=Math.max(0,Math.min(20,properties.getGreenhousePayRequestsPerRefresh())),attempts=0,visited=0;
        long started=System.nanoTime();
        while(!ordered.isEmpty()&&visited<ordered.size()&&attempts<budget&&clock.instant().isAfter(cooldown)&&System.nanoTime()-started<20_000_000_000L){
            Job job=ordered.get(Math.floorMod(cursor++,ordered.size()));visited++;
            if(job.isCompensationChecked()||job.getSalaryDisplay()!=null)continue;
            Entry cached=cache.get(job.getSourceJobId());if(cached!=null&&cached.expires.isAfter(now)&&Objects.equals(cached.sourceUpdated,job.getSourceUpdatedAt()))continue;
            String id=job.getSourceJobId();if(!id.matches("[A-Za-z0-9_-]{1,100}:[0-9]{1,30}"))continue;
            Entry previous=cache.get(id);if(previous!=null&&!Objects.equals(previous.sourceUpdated,job.getSourceUpdatedAt()))previous=null;attempts++;
            try{
                String[] parts=id.split(":",2);
                String body=client.get().uri("https://boards-api.greenhouse.io/v1/boards/"+parts[0]+"/jobs/"+parts[1]+"?pay_transparency=true").exchange((request,response)->{
                    if(!response.getStatusCode().is2xxSuccessful()){
                        if(response.getStatusCode().value()==429){Duration delay=JobSourceHttpClient.retryDelay(response.getHeaders(),0);try{cooldown=clock.instant().plus(delay.compareTo(Duration.ofHours(1))<0?Duration.ofHours(1):delay);}catch(RuntimeException invalid){cooldown=Instant.MAX;}}
                        throw new IllegalStateException("Pay detail unavailable");
                    }
                    byte[] bytes=response.getBody().readNBytes(2_000_001);if(bytes.length>2_000_000)throw new IllegalStateException("Pay detail exceeds limit");return new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
                });
                var listing=mapper.readTree(body);if(!listing.isObject()||!parts[1].equals(listing.path("id").asText()))throw new IllegalStateException("Unexpected pay detail");
                String pay=JobCompensation.greenhouse(listing);cache.put(id,new Entry(pay,now.plus(Duration.ofHours(24)),true,job.getSourceUpdatedAt()));job.setSalaryDisplay(pay);job.setCompensationChecked(true);
            }catch(Exception ignored){cache.put(id,new Entry(previous==null?null:previous.pay,now.plus(Duration.ofMinutes(5)),previous!=null&&previous.observed,job.getSourceUpdatedAt()));if(previous!=null&&previous.observed){job.setSalaryDisplay(previous.pay);job.setCompensationChecked(true);}}
            while(cache.size()>8192)cache.remove(cache.keySet().iterator().next());
        }
        org.slf4j.LoggerFactory.getLogger(GreenhousePayEnrichment.class).info("Greenhouse pay details: requests={}, cacheEntries={}, elapsedMs={}",attempts,cache.size(),(System.nanoTime()-started)/1_000_000);
    }
}
