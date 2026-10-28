package com.jobassistant.controller;

import com.jobassistant.dto.AuthRequest;
import com.jobassistant.dto.AuthResponse;
import com.jobassistant.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final com.jobassistant.service.AuthSessionService sessions;
    private final com.jobassistant.service.CurrentUserService current;
    private final com.jobassistant.security.JwtService jwt;
    private final boolean secure;

    public AuthController(AuthService authService,com.jobassistant.service.AuthSessionService sessions,com.jobassistant.service.CurrentUserService current,com.jobassistant.security.JwtService jwt,@org.springframework.beans.factory.annotation.Value("${auth.cookie-secure:true}") boolean secure) {
        this.authService = authService;
        this.sessions=sessions;this.current=current;this.jwt=jwt;this.secure=secure;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@jakarta.validation.Valid @RequestBody AuthRequest request) {
        if (request.getPassword().length()<8 || request.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Use a password of at least 8 characters and at most 72 UTF-8 bytes");
        return granted(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@jakarta.validation.Valid @RequestBody AuthRequest request) {
        if(request.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Password exceeds the supported UTF-8 length.");
        return granted(authService.login(request));
    }

    @PostMapping(value="/refresh",consumes="application/json")
    public ResponseEntity<AuthResponse> refresh(@CookieValue(name="pathwise_refresh",required=false) String refresh){
        var grant=sessions.refresh(refresh);
        if(grant==null)return ResponseEntity.status(401).header("Set-Cookie",cookie("",0)).build();
        return granted(grant);
    }
    @PostMapping(value="/logout",consumes="application/json")
    public ResponseEntity<Void> logout(@CookieValue(name="pathwise_refresh",required=false) String refresh,jakarta.servlet.http.HttpServletRequest request){
        String sid=null;Long owner=null;var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null&&auth.getPrincipal() instanceof org.springframework.security.core.userdetails.UserDetails){
            owner=current.getCurrentUserId();
            String header=request.getHeader("Authorization");if(header!=null&&header.startsWith("Bearer "))try{sid=jwt.extractClaim(header.substring(7),c->c.get("sid",String.class));}catch(RuntimeException expired){/* The refresh credential still identifies its own session. */}
        }
        if(sid==null&&refresh==null&&owner!=null)sessions.logoutAll(owner);
        else if(!sessions.logout(refresh,sid,owner))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Your account changed in another tab. Refresh before signing out.");
        return ResponseEntity.noContent().header("Set-Cookie",cookie("",0)).build();
    }
    @PostMapping(value="/logout-all",consumes="application/json")
    public ResponseEntity<Void> logoutAll(){sessions.logoutAll(current.getCurrentUserId());return ResponseEntity.noContent().header("Set-Cookie",cookie("",0)).build();}
    private ResponseEntity<AuthResponse> granted(AuthResponse grant){return ResponseEntity.ok().header("Cache-Control","no-store").header("Set-Cookie",cookie(grant.getRefreshToken(),604800)).body(new AuthResponse(grant.getAccessToken(),null));}
    private String cookie(String value,long age){return org.springframework.http.ResponseCookie.from("pathwise_refresh",value).httpOnly(true).secure(secure).sameSite("Strict").path("/api/v1/auth").maxAge(age).build().toString();}
}
