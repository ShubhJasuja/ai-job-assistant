package com.jobassistant.controller;
import com.jobassistant.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notifications;
    public NotificationController(NotificationService notifications){this.notifications=notifications;}
    @GetMapping("/preferences") public ResponseEntity<NotificationService.View> get(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(notifications.get());}
    @PutMapping("/preferences") public ResponseEntity<NotificationService.View> save(@Valid @RequestBody NotificationService.Input input){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(notifications.save(input));}
    public record Unsubscribe(@NotBlank @Size(max=100) String token){}
    @PostMapping("/unsubscribe") public ResponseEntity<?> unsubscribe(@Valid @RequestBody Unsubscribe input){notifications.unsubscribe(input.token());return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("message","Email notifications are off. Your account, searches and application records are kept."));}
}
