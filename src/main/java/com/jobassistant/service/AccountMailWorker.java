package com.jobassistant.service;

import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;

@Component
public class AccountMailWorker {
    private final AccountMailService mail;
    private final com.jobassistant.repository.AccountActionTokenRepository tokens;
    public AccountMailWorker(AccountMailService mail,com.jobassistant.repository.AccountActionTokenRepository tokens){this.mail=mail;this.tokens=tokens;}
    @Scheduled(scheduler="notificationScheduler",initialDelayString="${account-mail.initial-delay-ms:10000}",fixedDelayString="${account-mail.interval-ms:10000}")
    public void deliver(){for(int i=0;i<5&&mail.deliverOne();i++){/* Bounded queue drain. */}}
    @Scheduled(scheduler="notificationScheduler",initialDelayString="${account-mail.cleanup-delay-ms:3600000}",fixedDelay=86400000)
    @org.springframework.transaction.annotation.Transactional
    public void cleanup(){mail.cleanup();tokens.deleteExpired(java.time.Instant.now().minus(java.time.Duration.ofDays(1)));}
}
