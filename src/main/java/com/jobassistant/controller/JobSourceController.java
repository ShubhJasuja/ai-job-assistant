package com.jobassistant.controller;

import com.jobassistant.dto.JobRefreshSummary;
import com.jobassistant.service.JobRefreshService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/job-sources")
public class JobSourceController {
    private final JobRefreshService refreshService;
    private com.jobassistant.service.CompensationTaskStore compensation;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    public void configureCompensation(com.jobassistant.service.CompensationTaskStore compensation){this.compensation=compensation;}

    @org.springframework.web.bind.annotation.GetMapping("/compensation")
    public java.util.Map<String,Object> compensationStatus(){
        return compensation==null?java.util.Map.of("enabled",false):compensation.status();
    }

    public JobSourceController(JobRefreshService refreshService) {
        this.refreshService = refreshService;
    }

    @PostMapping("/refresh")
    public ResponseEntity<JobRefreshSummary> refresh() {
        return ResponseEntity.ok(refreshService.refresh());
    }
}
