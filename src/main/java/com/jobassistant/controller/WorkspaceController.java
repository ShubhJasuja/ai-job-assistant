package com.jobassistant.controller;
import com.jobassistant.service.WorkspaceService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1/workspace")
public class WorkspaceController {
    private final WorkspaceService service;
    public WorkspaceController(WorkspaceService service) { this.service=service; }
    @GetMapping("/items") public List<WorkspaceService.ItemResponse> list() { return service.list(); }
    @PostMapping("/items") public WorkspaceService.ItemResponse create(@Valid @RequestBody WorkspaceService.ItemRequest request) { return service.save(null,request); }
    @PutMapping("/items/{id}") public WorkspaceService.ItemResponse update(@PathVariable Long id,@Valid @RequestBody WorkspaceService.ItemRequest request) { return service.save(id,request); }
    public record Approval(String content, Long revision) {}
    @PostMapping("/items/{id}/approve") public WorkspaceService.ItemResponse approve(@PathVariable Long id,@RequestBody Approval approval) { return service.approve(id,approval.content(),approval.revision()); }
    @DeleteMapping("/items/{id}") public void delete(@PathVariable Long id) { service.delete(id); }
    @GetMapping("/trash") public List<WorkspaceService.ItemResponse> trash(){return service.trash();}
    @PostMapping("/items/{id}/restore") public WorkspaceService.ItemResponse restore(@PathVariable Long id){return service.restore(id);}
    @GetMapping("/profile") public WorkspaceService.ProfileResponse profile() { return service.profile(); }
    @PutMapping("/profile") public WorkspaceService.ProfileResponse profile(@Valid @RequestBody WorkspaceService.ProfileRequest request) { return service.profile(request); }
}
