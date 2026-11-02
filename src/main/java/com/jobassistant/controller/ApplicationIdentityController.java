package com.jobassistant.controller;
import com.jobassistant.service.ApplicationIdentityService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/application-profile")
public class ApplicationIdentityController {
    private final ApplicationIdentityService service;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.context.ApplicationEventPublisher events;
    @org.springframework.beans.factory.annotation.Autowired private com.jobassistant.service.CurrentUserService current;
    public ApplicationIdentityController(ApplicationIdentityService service){this.service=service;}
    @GetMapping public ApplicationIdentityService.View get(){return service.get();}
    @PutMapping public ApplicationIdentityService.View save(@Valid @RequestBody ApplicationIdentityService.Input input){var saved=service.save(input);if("READY".equals(saved.resumeStatus()))events.publishEvent(new com.jobassistant.service.ProductInsightService.ProfileEvent(current.getCurrentUserId()));return saved;}
    @DeleteMapping public void clear(){service.clear();}
    @GetMapping("/resumes/{id}/suggestions") public ApplicationIdentityService.Suggestions suggestions(@PathVariable Long id){return service.suggestions(id);}
}
