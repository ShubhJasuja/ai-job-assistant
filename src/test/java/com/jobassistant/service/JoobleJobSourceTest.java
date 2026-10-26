package com.jobassistant.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;

class JoobleJobSourceTest {
    JoobleProperties properties(){var p=new JoobleProperties();p.setEnabled(true);p.setTermsAccepted(true);p.setApiKey("fixture-key");p.setRequestBudget(10);p.setQueries(List.of("finance"));p.setPageSize(2);return p;}
    @Test void missingKeysAndUnapprovedUsageDoNotMakeRequests(){var p=new JoobleProperties();var budget=mock(ProviderRequestBudget.class);var source=new JoobleJobSource(p,budget,new ObjectMapper(),new JobSkillNormalizer(),RestClient.create());assertThat(source.fetchResult().configured()).isFalse();p.setEnabled(true);p.setApiKey("fixture-key");assertThat(source.fetchResult().configured()).isFalse();verifyNoInteractions(budget);}
    @Test void pagesAreBoundedDeduplicatedAndNeverTurnUpdatedDatesIntoPublicationDates(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var budget=mock(ProviderRequestBudget.class);
        server.expect(requestTo("https://in.jooble.org/api/fixture-key")).andExpect(method(HttpMethod.POST)).andExpect(content().json("{\"keywords\":\"finance\",\"location\":\"India\",\"page\":\"1\",\"ResultOnPage\":2,\"companysearch\":false}")).andRespond(withSuccess("{\"totalCount\":3,\"jobs\":[{\"id\":1,\"title\":\"Finance Intern\",\"company\":\"Example\",\"location\":\"Agra, Uttar Pradesh\",\"snippet\":\"&lt;p&gt;Maintain records &amp;amp; reports&lt;/p&gt;\",\"type\":\"Full-time\",\"updated\":\"2026-10-25T00:00:00Z\",\"link\":\"https://in.jooble.org/jdp/1\"},{\"id\":2,\"title\":\"Accountant\",\"company\":\"Example\",\"location\":\"India\",\"link\":\"https://in.jooble.org/jdp/2\"}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://in.jooble.org/api/fixture-key")).andExpect(content().json("{\"page\":\"2\"}")).andRespond(withSuccess("{\"totalCount\":3,\"jobs\":[{\"id\":2,\"title\":\"Accountant\",\"company\":\"Example\",\"location\":\"India\",\"link\":\"https://in.jooble.org/jdp/2\"}]}",MediaType.APPLICATION_JSON));
        var source=new JoobleJobSource(properties(),budget,new ObjectMapper(),new JobSkillNormalizer(),builder.build());var result=source.fetchResult();assertThat(result.complete()).isTrue();assertThat(result.reconciliationWindowDays()).isEqualTo(14);assertThat(result.jobs()).hasSize(2);var job=result.jobs().getFirst();assertThat(job.getDescription()).isEqualTo("Maintain records & reports");assertThat(job.getPostedDate()).isNull();assertThat(job.getSourceUpdatedAt()).isNotNull();assertThat(job.isDescriptionSnippet()).isTrue();assertThat(job.getSource()).isEqualTo("jooble");assertThat(job.getEmploymentType()).isEqualTo("INTERNSHIP");verify(budget,times(2)).reserve(anyString(),eq(10L));server.verify();
    }
    @Test void retriesConsumeAllowanceAndRateLimitsPersistADeferredBoundary(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var budget=mock(ProviderRequestBudget.class);var source=new JoobleJobSource(properties(),budget,new ObjectMapper(),new JobSkillNormalizer(),builder.build());
        server.expect(requestTo("https://in.jooble.org/api/fixture-key")).andRespond(withServerError());server.expect(requestTo("https://in.jooble.org/api/fixture-key")).andRespond(withSuccess("{\"totalCount\":0,\"jobs\":[]}",MediaType.APPLICATION_JSON));assertThat(source.fetchResult().complete()).isTrue();verify(budget,times(2)).reserve(anyString(),eq(10L));server.verify();
        var other=RestClient.builder();var rate=MockRestServiceServer.bindTo(other).build();rate.expect(requestTo("https://in.jooble.org/api/fixture-key")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After","60"));var blocked=new JoobleJobSource(properties(),budget,new ObjectMapper(),new JobSkillNormalizer(),other.build());assertThatThrownBy(blocked::fetchResult).hasMessageNotContaining("fixture-key");verify(budget).defer(anyString(),argThat(until->until.isAfter(java.time.Instant.now().plusSeconds(50))));rate.verify();
    }
    @Test void invalidKeyDoesNotRetryOrExposeTheCredential(){var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();server.expect(requestTo("https://in.jooble.org/api/fixture-key")).andRespond(withStatus(HttpStatus.FORBIDDEN));var budget=mock(ProviderRequestBudget.class);var source=new JoobleJobSource(properties(),budget,new ObjectMapper(),new JobSkillNormalizer(),builder.build());assertThatThrownBy(source::fetchResult).hasMessageNotContaining("fixture-key").hasNoCause();verify(budget).reserve(anyString(),eq(10L));server.verify();}
}
