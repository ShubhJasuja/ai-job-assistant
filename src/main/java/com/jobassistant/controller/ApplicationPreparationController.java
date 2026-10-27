package com.jobassistant.controller;
import com.jobassistant.service.assistance.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import java.util.List;

@RestController @RequestMapping("/api/v1/application-assistance")
public class ApplicationPreparationController {
    private final ApplicationPreparationService service;
    public ApplicationPreparationController(ApplicationPreparationService service){this.service=service;}
    @GetMapping("/jobs/{jobId}/capability") public ApplicationAdapterRegistry.Capability capability(@PathVariable Long jobId){return service.capability(jobId);}
    @GetMapping("/jobs/{jobId}/draft") public ResponseEntity<ApplicationPreparationService.View> forJob(@PathVariable Long jobId){var draft=service.forJob(jobId);return draft==null?ResponseEntity.noContent().build():ResponseEntity.ok(draft);}
    @GetMapping("/drafts") public List<ApplicationPreparationService.View> list(){return service.list();}
    @GetMapping("/summaries") public List<ApplicationPreparationService.Summary> summaries(){return service.summaries();}
    @PostMapping("/drafts") public ApplicationPreparationService.View save(@Valid @RequestBody ReviewedApplication.Input input){return service.save(input);}
    @PostMapping("/drafts/{id}/approve") public ApplicationPreparationService.View approve(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return service.approve(id,input);}
    @PostMapping("/drafts/{id}/fill") @ResponseStatus(HttpStatus.ACCEPTED) public ApplicationPreparationService.View fill(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return service.fill(id,input);}
    @PostMapping("/drafts/{id}/cancel") public ApplicationPreparationService.View cancel(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return service.cancel(id,input);}
    @PostMapping("/drafts/{id}/manual") public ApplicationPreparationService.View manual(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return service.manual(id,input);}
    @DeleteMapping("/drafts/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) public void discard(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){service.discard(id,input);}
    @PostMapping("/drafts/{id}/handoff") public ApplicationPreparationService.View handoff(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return service.handoff(id,input);}
    @PostMapping("/drafts/{id}/submit") @ResponseStatus(HttpStatus.ACCEPTED) public ApplicationPreparationService.View submit(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return service.submit(id,input);}
    @GetMapping("/drafts/{id}/attachment") public ResponseEntity<byte[]> attachment(@PathVariable Long id){var attachment=service.attachment(id);return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL,"no-store").header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+attachment.name()+"\"").contentType(MediaType.parseMediaType(attachment.contentType())).body(attachment.bytes());}
    @PostMapping("/drafts/{id}/browser-package") public ResponseEntity<ApplicationPreparationService.BrowserPackage> browserPackage(@PathVariable Long id,@Valid @RequestBody ReviewedApplication.Approval input){return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL,"no-store").header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"pathwise-application.json\"").body(service.browserPackage(id,input));}
}
