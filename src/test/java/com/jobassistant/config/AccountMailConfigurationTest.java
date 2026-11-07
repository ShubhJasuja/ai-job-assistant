package com.jobassistant.config;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountMailConfigurationTest {
    @Test
    void productionBrevoRelayRequiresAuthenticationAndStartTls() {
        var production = new MockEnvironment();
        production.setActiveProfiles("prod");
        var configuration = new AccountMailConfiguration();
        String host = "smtp-relay.brevo.com";

        assertThatThrownBy(() -> configuration.accountMailSender(host, 587, "", "", true, production))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> configuration.accountMailSender(host, 587, "fixture@smtp-brevo.com", "fixture-key", false, production))
            .isInstanceOf(IllegalStateException.class);

        var sender = (JavaMailSenderImpl) configuration.accountMailSender(host, 587,
            "fixture@smtp-brevo.com", "fixture-key", true, production);
        assertThat(sender.getHost()).isEqualTo(host);
        assertThat(sender.getPort()).isEqualTo(587);
        assertThat(sender.getJavaMailProperties())
            .containsEntry("mail.smtp.auth", "true")
            .containsEntry("mail.smtp.starttls.required", "true")
            .containsEntry("mail.smtp.ssl.checkserveridentity", "true");
    }
}
