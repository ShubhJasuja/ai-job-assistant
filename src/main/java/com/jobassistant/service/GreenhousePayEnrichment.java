package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import java.time.*;

/** Bounded compensation detail transport. Durable scheduling and caching live in CompensationTaskStore. */
@Component
public class GreenhousePayEnrichment {
    public record Detail(String pay,boolean observed,String status,Duration retryAfter) {}
    private final RestClient client;
    private final ObjectMapper mapper;
    @org.springframework.beans.factory.annotation.Autowired
    public GreenhousePayEnrichment(ObjectMapper mapper){this(mapper,client());}
    GreenhousePayEnrichment(ObjectMapper mapper,RestClient client){this.mapper=mapper;this.client=client;}
    private static RestClient client(){
        var factory=new JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(java.net.http.HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(factory).build();
    }
    /** One bounded request. The durable worker owns retries, pacing and cooldowns. */
    public Detail fetchDetail(String id){
        if(id==null||!id.matches("[A-Za-z0-9_-]{1,100}:[0-9]{1,30}"))return new Detail(null,false,"INVALID_ID",null);
        String[] parts=id.split(":",2);
        try{return client.get().uri("https://boards-api.greenhouse.io/v1/boards/"+parts[0]+"/jobs/"+parts[1]+"?pay_transparency=true").exchange((request,response)->{
            if(response.getStatusCode().value()==429){var delay=JobSourceHttpClient.retryDelay(response.getHeaders(),0);return new Detail(null,false,"RATE_LIMITED",delay.compareTo(Duration.ofHours(1))<0?Duration.ofHours(1):delay);}
            if(!response.getStatusCode().is2xxSuccessful())return new Detail(null,false,"HTTP_"+response.getStatusCode().value(),null);
            byte[] bytes=response.getBody().readNBytes(2_000_001);
            if(bytes.length>2_000_000)return new Detail(null,false,"OVERSIZED",null);
            var listing=mapper.readTree(bytes);
            if(!listing.isObject()||!parts[1].equals(listing.path("id").asText()))return new Detail(null,false,"INVALID_RESPONSE",null);
            String pay=JobCompensation.greenhouse(listing);
            if(pay==null)pay=JobCompensation.description(JobText.cleanHtml(listing.path("content").asText("")));
            return new Detail(pay,true,pay==null?"NOT_DISCLOSED":"DISCLOSED",null);
        });}catch(Exception ignored){return new Detail(null,false,"UNAVAILABLE",null);}
    }
}
