package com.jobassistant.controller;

import com.jobassistant.repository.JobRepository;
import com.jobassistant.service.*;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/v1/public/job-sources")
public class PublicSourceStatusController {
    private final JobSourceHealthRegistry health;private final JobRepository jobs;private final JobSourceProperties properties;
    @org.springframework.beans.factory.annotation.Autowired private JoobleProperties jooble;
    @org.springframework.beans.factory.annotation.Autowired private JoobleJobSource joobleSource;
    public PublicSourceStatusController(JobSourceHealthRegistry health,JobRepository jobs,JobSourceProperties properties){this.health=health;this.jobs=jobs;this.properties=properties;}
    @GetMapping public Map<String,Object> status(){
        List<Map<String,Object>> catalog=jobs.sourceCatalogSummary().stream().map(row->{Map<String,Object> m=new LinkedHashMap<>();m.put("source",row[0]);m.put("activeJobs",row[1]);m.put("lastObservedAt",row[2]);return m;}).toList();
        var configuration=Map.of("jooble",Map.of("enabled",jooble.disabledReason()==null,"reason",Objects.toString(jooble.disabledReason(),"Bounded India search snapshots; publication dates may be unavailable."),"requestsUsed",joobleSource.requestsUsed(),"requestAllowance",jooble.getRequestBudget()));
        return Map.of("sources",health.snapshot(),"catalog",catalog,"automaticRefresh",properties.isScheduleEnabled(),"defaultIntervalMs",properties.getRefreshIntervalMs(),"configuration",configuration);
    }
}
