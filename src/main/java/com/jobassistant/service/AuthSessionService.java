package com.jobassistant.service;

import com.jobassistant.dto.AuthResponse;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import com.jobassistant.security.JwtService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Refresh credentials are opaque, hashed at rest, single-use and bound to a revocable session. */
@Service
public class AuthSessionService {
    private final AuthSessionRepository sessions;
    private final AuthRefreshTokenRepository tokens;
    private final UserRepository users;
    private final JwtService jwt;
    public AuthSessionService(AuthSessionRepository sessions,AuthRefreshTokenRepository tokens,UserRepository users,JwtService jwt){this.sessions=sessions;this.tokens=tokens;this.users=users;this.jwt=jwt;}

    @Transactional
    public AuthResponse issue(User user){
        var owner=users.findForApplicationCreation(user.getId()).orElseThrow();
        var active=sessions.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtAsc(owner.getId(),Instant.now());
        for(int i=0;i<=active.size()-20;i++){active.get(i).setRevokedAt(Instant.now());sessions.save(active.get(i));}
        var session=new AuthSession();session.setId(UUID.randomUUID().toString());session.setUser(owner);session.setCreatedAt(Instant.now());session.setExpiresAt(Instant.now().plus(Duration.ofDays(7)));sessions.save(session);
        return grant(session);
    }
    @Transactional
    public AuthResponse refresh(String credential){
        var token=find(credential);if(token==null)return null;
        users.findForApplicationCreation(token.getSession().getUser().getId()).orElseThrow();
        // Re-read after the account lock: concurrent reuse must observe the first rotation.
        tokens.flush();
        entityManager.refresh(token);
        var session=token.getSession();entityManager.refresh(session);
        if(token.getConsumedAt()!=null){session.setRevokedAt(Instant.now());sessions.save(session);return null;}
        if(session.getRevokedAt()!=null||!session.getExpiresAt().isAfter(Instant.now()))return null;
        token.setConsumedAt(Instant.now());tokens.save(token);
        return grant(session);
    }
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    private AuthResponse grant(AuthSession session){
        byte[] bytes=new byte[48];new SecureRandom().nextBytes(bytes);String secret=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var token=new AuthRefreshToken();token.setTokenHash(hash(secret));token.setSession(session);tokens.save(token);
        return new AuthResponse(jwt.generateAccessToken(session.getUser(),session.getId()),secret);
    }
    private AuthRefreshToken find(String credential){return credential==null||!credential.matches("[A-Za-z0-9_-]{64}")?null:tokens.findById(hash(credential)).orElse(null);}
    @Transactional
    public boolean logout(String credential,String sessionId,Long authenticatedOwner){
        var token=find(credential);
        var cookieSession=token==null?null:token.getSession();
        var bearerSession=sessionId==null?null:sessions.findById(sessionId).orElse(null);
        Long owner=authenticatedOwner!=null?authenticatedOwner:cookieSession==null?null:cookieSession.getUser().getId();
        var affected=new java.util.TreeMap<String,AuthSession>();
        if(cookieSession!=null)affected.put(cookieSession.getId(),cookieSession);
        if(bearerSession!=null)affected.put(bearerSession.getId(),bearerSession);
        for(var session:affected.values())if(!java.util.Objects.equals(owner,session.getUser().getId()))return false;
        if(owner==null||affected.isEmpty())return true;
        users.findForApplicationCreation(owner).orElseThrow();
        for(var session:affected.values()){
            entityManager.refresh(session);session.setRevokedAt(Instant.now());sessions.save(session);
        }
        return true;
    }
    @Transactional
    public void logoutAll(Long userId){var user=users.findForApplicationCreation(userId).orElseThrow();user.setAuthVersion(user.getAuthVersion()+1);users.save(user);sessions.revokeAll(userId,Instant.now());}
    @Transactional(readOnly=true)
    public boolean accepts(String token,String email){
        var user=users.findByEmail(email).orElse(null);if(user==null)return false;
        Number version=jwt.extractClaim(token,c->c.get("authVersion",Number.class));
        if(user.getAuthVersion()!=(version==null?0:version.longValue()))return false;
        String id=jwt.extractClaim(token,c->c.get("sid",String.class));
        return id==null||sessions.existsByIdAndUserEmailAndRevokedAtIsNullAndExpiresAtAfter(id,email,Instant.now());
    }
    @Transactional
    @org.springframework.scheduling.annotation.Scheduled(initialDelayString="${auth.session-cleanup-delay-ms:3600000}",fixedDelayString="${auth.session-cleanup-interval-ms:86400000}")
    public void cleanExpired(){tokens.deleteExpiredBefore(Instant.now());sessions.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(30)));}
    private String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
}
