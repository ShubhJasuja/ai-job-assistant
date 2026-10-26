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

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@jakarta.validation.Valid @RequestBody AuthRequest request) {
        if (request.getPassword().length()<8 || request.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Use a password of at least 8 characters and at most 72 UTF-8 bytes");
        return ResponseEntity.ok(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@jakarta.validation.Valid @RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }
}
