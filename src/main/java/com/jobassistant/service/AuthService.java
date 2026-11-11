package com.jobassistant.service;

import com.jobassistant.dto.AuthRequest;
import com.jobassistant.dto.AuthResponse;
import com.jobassistant.entity.User;
import com.jobassistant.entity.CandidateProfile;
import com.jobassistant.repository.CandidateProfileRepository;
import com.jobassistant.repository.UserRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles registration and login.
 * Passwords are stored ONLY as BCrypt hashes — never plaintext.
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final CandidateProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final AuthSessionService sessions;
    private final AccountRecoveryService recovery;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;

    public AuthService(UserRepository userRepository,
                       CandidateProfileRepository profileRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,AuthSessionService sessions,
                       AccountRecoveryService recovery) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.sessions=sessions;
        this.recovery=recovery;
    }

    @Transactional
    public AuthResponse register(AuthRequest request) {
        request.setEmail(request.getEmail().trim().toLowerCase(java.util.Locale.ROOT));
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Email already registered");
        }

        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .name(request.getName()==null || request.getName().isBlank() ? request.getEmail().split("@")[0] : request.getName().trim())
                .build();

        User saved = userRepository.save(user);

        // Create an associated candidate profile in the same transaction so that
        // GET /api/v1/profile can always retrieve it for a registered user.
        CandidateProfile profile = CandidateProfile.builder()
                .user(saved)
                .headline(request.getPreferredRole())
                .preferredRoles(request.getPreferredRole())
                .preferredLocations(request.getLocation())
                .build();
        profileRepository.save(profile);

        AuthResponse grant = sessions.issue(saved);
        recovery.queueInitialVerification(saved);
        return grant;
    }

    @Transactional
    public AuthResponse login(AuthRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                .orElseThrow(() -> new org.springframework.security.authentication.BadCredentialsException("Invalid email or password"));
        user=userRepository.findForApplicationCreation(user.getId()).orElseThrow();
        entityManager.refresh(user);
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(user.getEmail(), request.getPassword())
        );

        AuthResponse grant = sessions.issue(user);
        recovery.onSignIn(user, request.getTimeZone());
        return grant;
    }
}
