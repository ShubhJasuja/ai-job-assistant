package com.jobassistant.controller;

import com.jobassistant.service.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController @RequestMapping("/api/v1/account")
public class AccountDataController {
    private final AccountDataService data;private final CurrentUserService current;private final boolean secure;
    public AccountDataController(AccountDataService data,CurrentUserService current,@Value("${auth.cookie-secure:true}") boolean secure){this.data=data;this.current=current;this.secure=secure;}
    public record DeleteRequest(@NotBlank @Size(max=72) String password,@NotBlank @Size(max=40) String confirmation){}
    @GetMapping("/export")
    public ResponseEntity<StreamingResponseBody> export(){
        Long owner=current.getCurrentUserId();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("Content-Disposition","attachment; filename=\"pathwise-account.zip\"").contentType(MediaType.parseMediaType("application/zip")).body(output->data.export(owner,output));
    }
    @PostMapping("/delete")
    public ResponseEntity<Void> delete(@Valid @RequestBody DeleteRequest request){
        data.delete(current.getCurrentUserId(),request.password(),request.confirmation());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).header("Set-Cookie",ResponseCookie.from("pathwise_refresh","").path("/api/v1/auth").httpOnly(true).secure(secure).sameSite("Strict").maxAge(0).build().toString()).build();
    }
}
