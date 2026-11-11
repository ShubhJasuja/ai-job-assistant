package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class AccountRecoveryService {
    private static final String VERIFY_EMAIL = "VERIFY_EMAIL";
    private static final DateTimeFormatter SIGN_IN_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT);
    public enum VerificationDelivery { NONE, QUEUED, SENT, FAILED }
    public record SecurityStatus(String email, boolean verified, boolean accountEmail, VerificationDelivery verificationDelivery) {}
    private final UserRepository users;
    private final AccountActionTokenRepository tokens;
    private final AccountMailService mail;
    private final AuthSessionService sessions;
    private final PasswordEncoder passwords;
    private final boolean signInEmails;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    public AccountRecoveryService(UserRepository users,AccountActionTokenRepository tokens,AccountMailService mail,AuthSessionService sessions,PasswordEncoder passwords,
            @org.springframework.beans.factory.annotation.Value("${account-mail.sign-in-enabled:true}") boolean signInEmails){
        this.users=users;this.tokens=tokens;this.mail=mail;this.sessions=sessions;this.passwords=passwords;
        this.signInEmails=signInEmails;
    }
    @Transactional
    public void forgot(String email){
        requireMail();users.findByEmailIgnoreCase(email.trim()).ifPresent(u->queue(u.getId(),"RESET_PASSWORD"));
    }
    public SecurityStatus securityStatus(User owner) {
        boolean verified = owner.getEmailVerifiedAt() != null;
        VerificationDelivery delivery = VerificationDelivery.NONE;
        if (!verified && mail.available()) {
            delivery = tokens.findFirstByUserIdAndPurposeAndConsumedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(owner.getId(), VERIFY_EMAIL, Instant.now())
                .map(token -> switch (mail.deliveryState("account:" + token.getTokenHash()).orElse("")) {
                    case "PENDING" -> VerificationDelivery.QUEUED;
                    case "SENT" -> VerificationDelivery.SENT;
                    default -> VerificationDelivery.FAILED;
                }).orElse(VerificationDelivery.NONE);
        }
        return new SecurityStatus(owner.getEmail(), verified, mail.available(), delivery);
    }

    @Transactional
    public SecurityStatus requestVerification(Long ownerId) {
        var owner = users.findForApplicationCreation(ownerId).orElseThrow();
        em.refresh(owner);
        if (owner.getEmailVerifiedAt() == null) {
            requireMail();
            if (!queue(owner, VERIFY_EMAIL)) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Please wait at least a minute between requests. You can request up to five verification emails per day.");
            }
        }
        return securityStatus(owner);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void queueInitialVerification(User owner) {
        if (mail.available()) queue(owner, VERIFY_EMAIL);
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void onSignIn(User owner, String timeZone) {
        if (!mail.available()) return;
        Instant now = Instant.now();
        if (owner.getEmailVerifiedAt() == null) {
            if (!tokens.existsByUserIdAndPurposeAndConsumedAtIsNullAndExpiresAtAfter(owner.getId(), VERIFY_EMAIL, now))
                queue(owner, VERIFY_EMAIL);
            return;
        }
        if (signInEmails) {
            String time = formatSignInTime(now, timeZone);
            String body = "There was a successful sign-in to your Pathwise account at " + time
                + ".\n\nIf this was you, no action is needed. If you don't recognize this sign-in, reset your password.\n\n"
                + mail.origin() + "/#account/forgot\n\nA password reset signs out existing sessions.";
            mail.enqueue(owner, "New sign-in to Pathwise", body, "sign-in:" + UUID.randomUUID(), now.plus(Duration.ofHours(24)));
        }
    }

    private static String formatSignInTime(Instant now, String timeZone) {
        if (timeZone != null && timeZone.length() <= 64) {
            try {
                var local = now.atZone(ZoneId.of(timeZone));
                if (!local.getOffset().equals(ZoneOffset.UTC)) {
                    return SIGN_IN_TIME.format(local) + " (UTC" + local.getOffset() + ")";
                }
            } catch (DateTimeException invalid) {
                // A browser's display preference must never prevent sign-in.
            }
        }
        return SIGN_IN_TIME.withZone(ZoneOffset.UTC).format(now) + " UTC";
    }

    private void queue(Long ownerId,String purpose){
        var owner=users.findForApplicationCreation(ownerId).orElseThrow();em.refresh(owner);
        queue(owner,purpose);
    }
    private boolean queue(User owner,String purpose){
        Long ownerId=owner.getId();
        boolean resetting = "RESET_PASSWORD".equals(purpose);
        if(!resetting&&owner.getEmailVerifiedAt()!=null)return false;
        // Account-row serialization also makes the cooldown shared across API instances.
        if(tokens.existsByUserIdAndPurposeAndCreatedAtAfter(ownerId,purpose,Instant.now().minusSeconds(60)))return false;
        if(tokens.countByUserIdAndPurposeAndCreatedAtAfter(ownerId,purpose,Instant.now().minus(Duration.ofDays(1)))>=5)return false;
        if (resetting) {
            tokens.consumeAll(ownerId,purpose,Instant.now());
            mail.cancelConsumedLinks(ownerId);
        }
        byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
        String raw=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var token=new AccountActionToken();token.setTokenHash(hash(raw));token.setUser(owner);token.setPurpose(purpose);
        token.setCreatedAt(Instant.now());token.setExpiresAt(Instant.now().plus("RESET_PASSWORD".equals(purpose)?Duration.ofMinutes(30):Duration.ofHours(24)));
        tokens.save(token);
        String action = resetting ? "reset-password" : "verify-email";
        String subject = resetting ? "Reset your Pathwise password" : "Verify your Pathwise email address";
        String introduction = resetting ? "Use the link below to choose a new password for your Pathwise account."
            : "Confirm this email address for your Pathwise account.";
        String body = introduction + "\n\n" + mail.origin() + "/#account/" + action + "/" + raw
            + "\n\nThis link can be used once and expires in " + (resetting ? "30 minutes" : "24 hours")
            + ". If you didn’t request this, you can ignore this email.";
        mail.enqueue(owner,subject,body,"account:"+token.getTokenHash(),token.getExpiresAt());
        return true;
    }
    @Transactional
    public void reset(String credential,String password){
        validatePassword(password);
        var token=consume(credential,"RESET_PASSWORD");var owner=token.getUser();
        owner.setPasswordHash(passwords.encode(password));users.save(owner);
        tokens.consumeAll(owner.getId(),"RESET_PASSWORD",Instant.now());mail.cancelConsumedLinks(owner.getId());sessions.logoutAll(owner.getId());
    }
    @Transactional
    public void verify(String credential){
        var token=consume(credential,VERIFY_EMAIL);
        var owner=token.getUser();
        owner.setEmailVerifiedAt(Instant.now());
        users.save(owner);
        tokens.consumeAll(owner.getId(),VERIFY_EMAIL,Instant.now());
        mail.cancelConsumedLinks(owner.getId());
    }
    @Transactional
    public void changePassword(Long ownerId,String currentPassword,String newPassword){
        validatePassword(newPassword);var owner=users.findForApplicationCreation(ownerId).orElseThrow();em.refresh(owner);
        if(currentPassword==null||currentPassword.getBytes(StandardCharsets.UTF_8).length>72||!passwords.matches(currentPassword,owner.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Current password is incorrect.");
        owner.setPasswordHash(passwords.encode(newPassword));users.save(owner);
        tokens.consumeAll(ownerId,"RESET_PASSWORD",Instant.now());mail.cancelConsumedLinks(ownerId);sessions.logoutAll(ownerId);
    }
    private AccountActionToken consume(String raw,String purpose){
        if(raw==null||!raw.matches("[A-Za-z0-9_-]{43}"))throw invalid();
        var token=tokens.findById(hash(raw)).orElseThrow(this::invalid);
        var owner=users.findForApplicationCreation(token.getUser().getId()).orElseThrow();em.refresh(owner);em.refresh(token);
        if(!purpose.equals(token.getPurpose())||token.getConsumedAt()!=null||!token.getExpiresAt().isAfter(Instant.now()))throw invalid();
        token.setConsumedAt(Instant.now());tokens.save(token);return token;
    }
    private ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"This link is invalid or expired. Request a new link.");}
    private void requireMail(){if(!mail.available())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Account email is not configured yet. Contact the site owner.");}
    public static void validatePassword(String password){if(password==null||password.length()<8||password.getBytes(StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Use at least 8 characters and at most 72 UTF-8 bytes.");}
    private String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
}
