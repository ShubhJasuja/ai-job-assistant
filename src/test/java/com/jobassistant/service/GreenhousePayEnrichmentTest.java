package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import java.time.Duration;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GreenhousePayEnrichmentTest {
    private static final String URI="https://boards-api.greenhouse.io/v1/boards/example/jobs/1?pay_transparency=true";
    @Test void retrievesDisclosedRangeWithoutInventingItsPeriod(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URI)).andRespond(withSuccess("{\"id\":1,\"pay_input_ranges\":[{\"min_cents\":5000000,\"currency_type\":\"USD\"}]}",MediaType.APPLICATION_JSON));
        var result=new GreenhousePayEnrichment(new ObjectMapper(),builder.build()).fetchDetail("example:1");
        assertThat(result.observed()).isTrue();assertThat(result.pay()).isEqualTo("From USD 50,000 (period not specified)");server.verify();
    }
    @Test void emptyPayIsARealObservationButFailedOrWrongPostingIsNot(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URI)).andRespond(withSuccess("{\"id\":1,\"pay_input_ranges\":[]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(URI)).andRespond(withSuccess("{\"id\":2}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(URI)).andRespond(withServerError());
        var client=new GreenhousePayEnrichment(new ObjectMapper(),builder.build());
        assertThat(client.fetchDetail("example:1").status()).isEqualTo("NOT_DISCLOSED");
        assertThat(client.fetchDetail("example:1").observed()).isFalse();assertThat(client.fetchDetail("example:1").observed()).isFalse();server.verify();
    }
    @Test void rateLimitReturnsCooldownWithoutInlineRetries(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URI)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After","7200"));
        var result=new GreenhousePayEnrichment(new ObjectMapper(),builder.build()).fetchDetail("example:1");
        assertThat(result.observed()).isFalse();assertThat(result.retryAfter()).isGreaterThanOrEqualTo(Duration.ofHours(2));server.verify();
    }
    @Test void validatesDestinationAndBoundsBodyBeforeParsing(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URI)).andRespond(withSuccess("x".repeat(2_000_001),MediaType.APPLICATION_JSON));
        var client=new GreenhousePayEnrichment(new ObjectMapper(),builder.build());
        assertThat(client.fetchDetail("../../evil:1").status()).isEqualTo("INVALID_ID");assertThat(client.fetchDetail("example:1").status()).isEqualTo("OVERSIZED");server.verify();
    }
    @Test void retainsDisclosedStipendFromDetailDescription(){
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(URI)).andRespond(withSuccess("{\"id\":1,\"content\":\"<p>Stipend: INR 15,000/month.</p>\"}",MediaType.APPLICATION_JSON));
        var result=new GreenhousePayEnrichment(new ObjectMapper(),builder.build()).fetchDetail("example:1");
        assertThat(result.observed()).isTrue();assertThat(result.pay()).contains("15,000/month");server.verify();
    }
}
