package com.jobassistant.controller;

import com.jobassistant.dto.JobCreateRequest;
import com.jobassistant.dto.JobResponse;
import com.jobassistant.dto.JobSearchPage;
import com.jobassistant.dto.JobSearchSuggestion;
import com.jobassistant.service.JobService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.List;

/**
 * REST APIs for job ingestion and management.
 * Jobs are shared/global data.
 * Create/update/deactivate require authentication.
 * List/read are public (no user isolation needed for shared data).
 */
@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    public ResponseEntity<JobResponse> createJob(@Valid @RequestBody JobCreateRequest request) {
        JobResponse response = jobService.createJob(request);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> getJob(@PathVariable Long id) {
        return jobService.getJobById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping
    public ResponseEntity<List<JobResponse>> listJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Boolean remote,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String skill) {
        return ResponseEntity.ok(jobService.recentPage(keyword, company, location, remote, employmentType, active, skill, 0, 100, null).items());
    }

    @GetMapping("/search")
    public ResponseEntity<JobSearchPage<JobResponse>> searchJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Boolean remote,
            @RequestParam(required = false) String employmentType,
            @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) String skill,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(required = false) Integer postedWithinDays,
            @RequestParam(required=false) String source,
            @RequestParam(required=false) String arrangement,
            @RequestParam(required=false) String experience,
            @RequestParam(required=false) String capability,
            @RequestParam(defaultValue="RECENT") String sort,
            @RequestParam(required=false) String pay,
            @RequestParam(defaultValue = "24") int limit) {
        validatePageWindow(offset, limit);
        return ResponseEntity.ok(jobService.recentPage(
                keyword, company, location, remote, employmentType, active, skill, offset, limit, postedWithinDays,new com.jobassistant.service.JobFeedFilters(source,arrangement,experience,capability,sort,pay)));
    }

    private void validatePageWindow(int offset, int limit) {
        if (offset < 0 || offset > 10000 || limit < 1 || limit > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Offset must be non-negative and limit must be between 1 and 100");
        }
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<JobSearchSuggestion>> suggestions(
            @RequestParam String query,
            @RequestParam(defaultValue = "keyword") String field) {
        return ResponseEntity.ok(jobService.searchSuggestions(query, field));
    }

    @PutMapping("/{id}")
    public ResponseEntity<JobResponse> updateJob(@PathVariable Long id, @Valid @RequestBody JobCreateRequest request) {
        return ResponseEntity.ok(jobService.updateJob(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivateJob(@PathVariable Long id) {
        jobService.deactivateJob(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/duplicate-check")
    public ResponseEntity<Boolean> checkDuplicate(@RequestParam String source, @RequestParam String sourceJobId) {
        return ResponseEntity.ok(jobService.isDuplicate(source, sourceJobId));
    }
}
