package com.jobassistant.controller;

import com.jobassistant.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api/v1")
public class AccountSecurityController {
    private final AccountRecoveryService recovery;
    private final AccountMailService mail;
    private final CurrentUserService current;
    public AccountSecurityController(AccountRecoveryService recovery,AccountMailService mail,CurrentUserService current){this.recovery=recovery;this.mail=mail;this.current=current;}
    public record EmailRequest(@NotBlank @Email @Size(max=254) String email){}
    public record LinkRequest(@NotBlank @Size(max=100) String token){}
    public record ResetRequest(@NotBlank @Size(max=100) String token,@NotBlank @Size(max=72) String password){}
    public record ChangeRequest(@NotBlank @Size(max=72) String currentPassword,@NotBlank @Size(max=72) String password){}
    @GetMapping("/auth/capabilities")
    public ResponseEntity<?> capabilities(){return noStore(Map.of("accountEmail",mail.available()));}
    @PostMapping("/auth/password/forgot")
    public ResponseEntity<?> forgot(@Valid @RequestBody EmailRequest request){recovery.forgot(request.email());return noStore(Map.of("message","If an account exists for this address, a reset link will be queued. Check your inbox and spam folder."));}
    @PostMapping("/auth/password/reset")
    public ResponseEntity<?> reset(@Valid @RequestBody ResetRequest request){recovery.reset(request.token(),request.password());return noStore(Map.of("message","Password updated. Sign in again on your devices."));}
    @PostMapping("/auth/email/verify")
    public ResponseEntity<?> verify(@Valid @RequestBody LinkRequest request){recovery.verify(request.token());return noStore(Map.of("message","Email address verified. You can return to Pathwise."));}
    @GetMapping("/account/security")
    public ResponseEntity<?> status(){var user=current.getCurrentUser();return noStore(Map.of("email",user.getEmail(),"verified",user.getEmailVerifiedAt()!=null,"accountEmail",mail.available()));}
    @PostMapping("/account/email/verification")
    public ResponseEntity<?> verification(){recovery.requestVerification(current.getCurrentUserId());return noStore(Map.of("message","A verification email has been queued if your address still needs verification. You can request another after one minute."));}
    @PostMapping("/account/password")
    public ResponseEntity<?> change(@Valid @RequestBody ChangeRequest request){recovery.changePassword(current.getCurrentUserId(),request.currentPassword(),request.password());return noStore(Map.of("message","Password updated. Sign in again on your devices."));}
    private ResponseEntity<?> noStore(Object body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
}
