package com.jobassistant.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.javamail.*;

@Configuration
public class AccountMailConfiguration {
    @Bean @ConditionalOnProperty(name="account-mail.enabled",havingValue="true")
    JavaMailSender accountMailSender(@Value("${account-mail.smtp-host:}") String host,
            @Value("${account-mail.smtp-port:587}") int port,
            @Value("${account-mail.smtp-user:}") String user,
            @Value("${account-mail.smtp-password:}") String password,
            @Value("${account-mail.starttls:true}") boolean tls,
            org.springframework.core.env.Environment environment) {
        if (host.isBlank() || port < 1 || port > 65535 || user.isBlank() != password.isBlank()
                || environment.matchesProfiles("prod") && (!tls || user.isBlank()))
            throw new IllegalStateException("Email requires an SMTP host and valid port. Production requires authenticated STARTTLS.");
        var sender=new JavaMailSenderImpl();
        sender.setHost(host);sender.setPort(port);sender.setUsername(user);sender.setPassword(password);
        var properties=sender.getJavaMailProperties();
        properties.setProperty("mail.smtp.auth",String.valueOf(!user.isBlank()));
        properties.setProperty("mail.smtp.starttls.enable",String.valueOf(tls));
        properties.setProperty("mail.smtp.starttls.required",String.valueOf(tls));
        properties.setProperty("mail.smtp.ssl.checkserveridentity","true");
        properties.setProperty("mail.smtp.connectiontimeout","5000");
        properties.setProperty("mail.smtp.timeout","5000");
        properties.setProperty("mail.smtp.writetimeout","5000");
        return sender;
    }
}
