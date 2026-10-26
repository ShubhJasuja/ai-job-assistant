package com.jobassistant.service;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.properties.ConfigurationProperties;
import lombok.Getter;
import lombok.Setter;
import java.util.*;
@Component @ConfigurationProperties(prefix="job-sources.jooble") @Getter @Setter
public class JoobleProperties {
    private boolean enabled;
    private boolean termsAccepted;
    private String apiKey="";
    private long requestBudget;
    private int maxRequestsPerRefresh=4;
    private int maxPagesPerQuery=2;
    private int pageSize=50;
    private int staleDays=14;
    private List<String> queries=new ArrayList<>(List.of("internship","fresher","accountant","sales"));
    public String disabledReason(){if(!enabled)return "Disabled. Configure an India API key, permitted usage and a request allowance to enable Jooble.";if(apiKey==null||apiKey.isBlank())return "An India-specific Jooble API key is required.";if(!termsAccepted)return "Confirm the provider's usage terms before enabling synchronization.";if(requestBudget<=0)return "Configure a finite request allowance; the free plan is not unlimited.";if(queries==null||queries.stream().allMatch(String::isBlank))return "Configure at least one search query.";return null;}
}
