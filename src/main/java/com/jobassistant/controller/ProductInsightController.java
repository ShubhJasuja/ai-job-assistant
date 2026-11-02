package com.jobassistant.controller;
import com.jobassistant.service.ProductInsightService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
@RestController @RequestMapping("/api/v1/product-insights")
public class ProductInsightController {
    private final ProductInsightService service;
    public ProductInsightController(ProductInsightService service){this.service=service;}
    public record Consent(@NotNull Boolean enabled){}
    public record Feedback(@NotBlank @Pattern(regexp="BUG|SUGGESTION|EXPERIENCE") String category,@NotBlank @Size(max=2000) String message){}
    private <T> ResponseEntity<T> privateResponse(T value){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(value);}
    @GetMapping public ResponseEntity<?> get(){return privateResponse(service.get());}
    @GetMapping("/consent") public ResponseEntity<?> consent(){return privateResponse(java.util.Map.of("enabled",service.consent()));}
    @PutMapping("/consent") public ResponseEntity<?> consent(@Valid @RequestBody Consent input){return privateResponse(service.consent(input.enabled()));}
    @PostMapping("/visit") public ResponseEntity<Void> visit(){service.visit();return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();}
    @PostMapping("/feedback") public ResponseEntity<?> feedback(@Valid @RequestBody Feedback input){return privateResponse(service.feedback(input.category(),input.message()));}
    @DeleteMapping("/feedback/{id}") public ResponseEntity<?> remove(@PathVariable String id){return privateResponse(service.remove(id));}
    @GetMapping("/metrics") public ResponseEntity<?> metrics(){return privateResponse(service.metrics());}
    @GetMapping("/review") public ResponseEntity<?> review(){return privateResponse(service.review());}
}
