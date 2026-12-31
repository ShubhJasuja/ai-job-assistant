package com.jobassistant.config;

import com.jobassistant.service.AccountMailService;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountMailConfigurationTest {
    @Test
    void productionMailLinksUseTheTrustedWebsiteOrigin() {
        var production = new MockEnvironment().withProperty("app.cors.allowed-origins", "https://pathwise.example");
        production.setActiveProfiles("prod");
        var key = Base64.getEncoder().encodeToString(new byte[32]);

        assertThat(new AccountMailService(null, null, true, "accounts@pathwise.example",
            "https://pathwise.example", key, production).available()).isTrue();
        for (String origin : new String[] {"https://api.pathwise.example", "http://localhost:5173", "relative-path"}) {
            assertThatThrownBy(() -> new AccountMailService(null, null, true, "accounts@pathwise.example",
                origin, key, production)).isInstanceOf(IllegalStateException.class);
        }
    }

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
