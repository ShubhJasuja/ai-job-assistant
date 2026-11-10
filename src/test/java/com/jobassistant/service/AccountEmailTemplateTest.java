package com.jobassistant.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AccountEmailTemplateTest {
    @Test
    void rendersOnlyAnExactAccountLinkAndEscapesText() {
        String origin = "https://app.example.test";
        String route = "/#account/reset-password/" + "a".repeat(43);
        String text = "Use <this> link.\n\n" + origin + route;
        assertThat(AccountEmailTemplate.render("account:fixture", "Reset <password>", text, origin))
            .contains("Use &lt;this&gt; link.", "Reset &lt;password&gt;", "href=\"" + origin + route + "\"");
        assertThat(AccountEmailTemplate.render("notification:fixture", "Digest", text, origin)).isNull();
        assertThat(AccountEmailTemplate.render("sign-in:fixture", "Sign in", text, origin)).isNull();
        assertThat(AccountEmailTemplate.render("account:fixture", "Reset", "https://other.example.test" + route, origin)).isNull();
        assertThat(AccountEmailTemplate.render("account:fixture", "Reset", origin + route + "\n\n" + origin + route, origin)).isNull();
    }
}
