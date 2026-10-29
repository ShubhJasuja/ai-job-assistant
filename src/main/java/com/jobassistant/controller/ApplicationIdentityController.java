package com.jobassistant.controller;
import com.jobassistant.service.ApplicationIdentityService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/application-profile")
public class ApplicationIdentityController {
    private final ApplicationIdentityService service;
    public ApplicationIdentityController(ApplicationIdentityService service){this.service=service;}
    @GetMapping public ApplicationIdentityService.View get(){return service.get();}
    @PutMapping public ApplicationIdentityService.View save(@Valid @RequestBody ApplicationIdentityService.Input input){return service.save(input);}
    @DeleteMapping public void clear(){service.clear();}
    @GetMapping("/resumes/{id}/suggestions") public ApplicationIdentityService.Suggestions suggestions(@PathVariable Long id){return service.suggestions(id);}
}
