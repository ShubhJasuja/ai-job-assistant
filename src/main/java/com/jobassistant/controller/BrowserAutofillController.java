package com.jobassistant.controller;
import com.jobassistant.service.BrowserAutofillService;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api/v1/browser-autofill")
public class BrowserAutofillController {
    private final BrowserAutofillService service;
    public BrowserAutofillController(BrowserAutofillService service){this.service=service;}
    @GetMapping("/exports") public ResponseEntity<?> history(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.history());}
    @PostMapping("/package") public ResponseEntity<?> packet(@Valid @RequestBody BrowserAutofillService.Input input){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.prepare(input));}
    @PostMapping("/details") public ResponseEntity<?> details(@Valid @RequestBody BrowserAutofillService.DetailsInput input){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.details(input));}
    @PostMapping("/check") public ResponseEntity<?> check(@Valid @RequestBody BrowserAutofillService.Check input){service.check(input);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("valid",true));}
    @PostMapping("/report") public ResponseEntity<?> report(@Valid @RequestBody BrowserAutofillService.Report input){service.report(input);return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("message","Browser-reported fill recorded. No employer submission or receipt is claimed."));}
}
