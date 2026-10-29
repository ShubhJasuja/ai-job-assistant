package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** The same supported discovery filters are used for opening searches and scheduled matching. */
public record SavedJobSearch(String keyword,String company,String location,String skill,Boolean remote,
        String employmentType,Integer postedWithinDays,JobFeedFilters feed) {
    public static SavedJobSearch read(ObjectMapper json,String content){
        try{
            JsonNode value=json.readTree(content);if(!value.isObject())throw new IllegalArgumentException();
            Set<String> allowed=Set.of("keyword","company","location","skill","remote","employmentType","postedWithinDays","source","arrangement","experience","capability","pay","sort");
            var names=value.fieldNames();while(names.hasNext())if(!allowed.contains(names.next()))throw new IllegalArgumentException();
            Integer days=null;String raw=text(value,"postedWithinDays");if(raw!=null){days=Integer.valueOf(raw);if(days<1||days>365)throw new IllegalArgumentException();}
            Boolean remote=null;if(value.hasNonNull("remote")){if(!value.get("remote").isBoolean())throw new IllegalArgumentException();remote=value.get("remote").asBoolean();}
            var feed=new JobFeedFilters(text(value,"source"),text(value,"arrangement"),text(value,"experience"),text(value,"capability"),text(value,"sort"),text(value,"pay"));
            valid(feed.arrangement(),Set.of("REMOTE","HYBRID","ON_SITE"));valid(feed.experience(),Set.of("ENTRY_LEVEL","MID_LEVEL","SENIOR","UNKNOWN"));valid(feed.capability(),Set.of("EXTERNAL_APPLY","DIRECT_APPLY","ASSISTED_APPLY","MANUAL_COMPLETION_REQUIRED","UNAVAILABLE"));valid(feed.sort(),Set.of("RECENT","RELEVANCE"));valid(feed.pay(),Set.of("DISCLOSED","INTERNSHIP_WITH_PAY"));if(feed.source()!=null&&!feed.source().matches("[a-z0-9_-]{1,80}"))throw new IllegalArgumentException();
            return new SavedJobSearch(text(value,"keyword"),text(value,"company"),text(value,"location"),text(value,"skill"),remote,text(value,"employmentType"),days,feed);
        }catch(Exception invalid){throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"This saved search has unsupported filters. Edit and save it before enabling alerts.");}
    }
    private static void valid(String value,Set<String> values){if(value!=null&&!values.contains(value))throw new IllegalArgumentException();}
    private static String text(JsonNode value,String key){JsonNode node=value.get(key);if(node==null||node.isNull())return null;if(!node.isTextual()&&!(key.equals("postedWithinDays")&&node.isIntegralNumber()))throw new IllegalArgumentException();String text=node.asText().trim();if(text.length()>255)throw new IllegalArgumentException();return text.isBlank()?null:text;}
}
