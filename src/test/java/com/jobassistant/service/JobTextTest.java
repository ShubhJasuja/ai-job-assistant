package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class JobTextTest {
    @Test
    void internalAndInternationalDoNotMakeAJobAnInternship() {
        assertThat(JobText.employmentType("Engineer", "Full-time work with internal international teams"))
                .isEqualTo("FULL_TIME");
        assertThat(JobText.employmentType("Engineer", "Build internet infrastructure")) .isNull();
    }

    @Test
    void recognizesExplicitEmploymentTypes() {
        assertThat(JobText.employmentType("Engineering Intern", "")).isEqualTo("INTERNSHIP");
        assertThat(JobText.employmentType("Summer internship", "")).isEqualTo("INTERNSHIP");
        assertThat(JobText.employmentType("Engineer (contract)", "")).isEqualTo("CONTRACT");
    }

    @Test void decodesNestedMarkupAndEntitiesWithoutScriptContent() {
        String cleaned=JobText.cleanHtml("&amp;lt;p&amp;gt;Build APIs &amp;amp; services&amp;lt;/p&amp;gt;&lt;script&gt;steal()&lt;/script&gt;&lt;ul&gt;&lt;li&gt;Java&nbsp;&amp; SQL&lt;/li&gt;&lt;/ul&gt;");
        assertThat(cleaned).contains("Build APIs & services", "Java & SQL").doesNotContain("<p>","&amp;","steal()");
        assertThat(JobText.cleanHtml(cleaned)).isEqualTo(cleaned);
    }
}
