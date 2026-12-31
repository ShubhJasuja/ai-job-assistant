package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.repository.OutboundEmailRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.crypto.Cipher;
import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;

/** Durable, encrypted-at-rest mail queue. SMTP acceptance is not recipient delivery. */
@Service
public class AccountMailService {
    private final OutboundEmailRepository emails;
    private final ObjectProvider<JavaMailSender> sender;
    private final boolean enabled;
    private final String from;
    private final String origin;
    private final byte[] key;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;

    public AccountMailService(OutboundEmailRepository emails,ObjectProvider<JavaMailSender> sender,
            @Value("${account-mail.enabled:false}") boolean enabled,
            @Value("${account-mail.from:}") String from,
            @Value("${account-mail.public-origin:}") String origin,
            @Value("${account-mail.encryption-key:}") String encryptionKey,
            org.springframework.core.env.Environment environment) {
        this.emails=emails;this.sender=sender;this.enabled=enabled;this.from=from;this.origin=origin;
        this.key=enabled?Base64.getDecoder().decode(encryptionKey):new byte[0];
        if(enabled){
            java.net.URI uri=java.net.URI.create(origin);
            boolean local="localhost".equals(uri.getHost())||"127.0.0.1".equals(uri.getHost());
            boolean production=environment.matchesProfiles("prod");
            if(key.length!=32||!from.matches("[^\\s@<>]+@[^\\s@<>]+\\.[^\\s@<>]+")||uri.getHost()==null||uri.getRawQuery()!=null||uri.getRawFragment()!=null||uri.getUserInfo()!=null||!(uri.getPath()==null||uri.getPath().isEmpty())||!("https".equals(uri.getScheme())||!production&&local&&"http".equals(uri.getScheme())))
                throw new IllegalStateException("Email requires a 32-byte base64 encryption key, sender and trusted HTTPS public origin (HTTP loopback only in development).");
            if(production&&(local||Arrays.stream(environment.getProperty("app.cors.allowed-origins","").split(",")).map(String::trim).noneMatch(origin::equals)))
                throw new IllegalStateException("Production email links must use an exact trusted public application origin.");
        }
    }
    public boolean available(){return enabled;}
    public String origin(){return origin;}
    public Optional<String> deliveryState(String key){return emails.findDeliveryState(key);}
    public String notificationUnsubscribeToken(Long owner){
        if(!enabled)throw new IllegalStateException("Email is not configured.");
        try{var mac=javax.crypto.Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));return owner+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(("notification-unsubscribe:"+owner).getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.GeneralSecurityException failure){throw new IllegalStateException("Could not create notification preference link.");}
    }
    public Long notificationUnsubscribeOwner(String token){
        if(!enabled||token==null||token.length()>100)throw new IllegalArgumentException("Invalid unsubscribe link.");
        try{Long owner=Long.valueOf(token.split("\\.",2)[0]);if(!java.security.MessageDigest.isEqual(notificationUnsubscribeToken(owner).getBytes(StandardCharsets.UTF_8),token.getBytes(StandardCharsets.UTF_8)))throw new IllegalArgumentException();return owner;}
        catch(RuntimeException invalid){throw new IllegalArgumentException("Invalid unsubscribe link.");}
    }
    @Transactional
    public void cancelConsumedLinks(Long owner){emails.cancelConsumedLinks(owner);}

    @Transactional
    public void enqueue(User owner,String subject,String body,String deduplicationKey,Instant expiresAt){
        if(!enabled)throw new IllegalStateException("Account email is not configured.");
        var mail=new OutboundEmail();mail.setId(UUID.randomUUID().toString());mail.setUser(owner);
        mail.setSubject(subject);mail.setDeduplicationKey(deduplicationKey);
        mail.setCreatedAt(Instant.now());mail.setNextAttemptAt(Instant.now());mail.setExpiresAt(expiresAt);
        mail.setState("PENDING");mail.setEncryptedBody(encrypt(mail.getId(),body));emails.save(mail);
    }

    @Transactional
    public boolean deliverOne(){
        if(!enabled)return false;
        var due=emails.lockDue(Instant.now(),PageRequest.of(0,1));if(due.isEmpty())return false;
        var mail=due.getFirst();em.refresh(mail);
        if(!"PENDING".equals(mail.getState())||mail.getNextAttemptAt().isAfter(Instant.now()))return false;
        if(!mail.getExpiresAt().isAfter(Instant.now())){mail.setState("EXPIRED");mail.setEncryptedBody(null);return true;}
        mail.setAttempts(mail.getAttempts()+1);
        try{
            var transport=sender.getObject();var message=transport.createMimeMessage();
            String plainText = decrypt(mail.getId(),mail.getEncryptedBody());
            String html = AccountEmailTemplate.render(mail.getDeduplicationKey(),mail.getSubject(),plainText,origin);
            var helper=new MimeMessageHelper(message,html != null,StandardCharsets.UTF_8.name());
            helper.setFrom(from, "Pathwise");helper.setTo(mail.getUser().getEmail());helper.setSubject(mail.getSubject());
            if (html == null) helper.setText(plainText);
            else helper.setText(plainText, html);
            message.setHeader("X-Pathwise-Message-ID",mail.getId());transport.send(message);
            mail.setState("SENT");mail.setSentAt(Instant.now());mail.setEncryptedBody(null);
        }catch(Exception unavailable){
            // Never log addresses, credentials, message bodies or provider exception text.
            mail.setNextAttemptAt(Instant.now().plusSeconds(Math.min(3600,60L<<(mail.getAttempts()-1))));
            if(mail.getAttempts()>=5){mail.setState("FAILED");mail.setEncryptedBody(null);}
        }
        return true;
    }
    @Transactional
    public void cleanup(){emails.expirePending(Instant.now());emails.deleteOld(Instant.now().minus(Duration.ofDays(30)));}
    private String encrypt(String id,String value){
        try{byte[] iv=new byte[12];new SecureRandom().nextBytes(iv);var cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted=cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));return Base64.getEncoder().encodeToString(java.nio.ByteBuffer.allocate(iv.length+encrypted.length).put(iv).put(encrypted).array());
        }catch(Exception failure){throw new IllegalStateException("Could not protect queued email.");}
    }
    private String decrypt(String id,String value)throws Exception{
        byte[] data=Base64.getDecoder().decode(value);var cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Arrays.copyOfRange(data,0,12)));cipher.updateAAD(id.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(Arrays.copyOfRange(data,12,data.length)),StandardCharsets.UTF_8);
    }
}
