package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.Job;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GreenhousePayEnrichmentTest {
    @Test void employerUpdateInvalidatesCachedPayAndFreshDescriptionIsNeverOverwritten(){
        var properties=new JobSourceProperties();properties.setGreenhousePayRequestsPerRefresh(1);var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        String uri="https://boards-api.greenhouse.io/v1/boards/example/jobs/1?pay_transparency=true";
        server.expect(requestTo(uri)).andRespond(withSuccess("{\"id\":1,\"pay_input_ranges\":[{\"min_cents\":5000000,\"currency_type\":\"USD\"}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(uri)).andRespond(withSuccess("{\"id\":1,\"pay_input_ranges\":[]}",MediaType.APPLICATION_JSON));
        var enrichment=new GreenhousePayEnrichment(new ObjectMapper(),properties,builder.build(),Clock.systemUTC());var first=job(1);first.setSourceUpdatedAt(LocalDateTime.of(2026,10,20,12,0));enrichment.enrich(List.of(first));
        var description=job(1);description.setSourceUpdatedAt(first.getSourceUpdatedAt());description.setSalaryDisplay("Employer disclosed salary: USD 60,000/year.");enrichment.enrich(List.of(description));assertThat(description.getSalaryDisplay()).contains("60,000/year");
        var changed=job(1);changed.setSourceUpdatedAt(first.getSourceUpdatedAt().plusHours(1));enrichment.enrich(List.of(changed));assertThat(changed.getSalaryDisplay()).isNull();assertThat(changed.isCompensationChecked()).isTrue();server.verify();
    }
    private Job job(int id){return Job.builder().source("greenhouse").sourceJobId("example:"+id).title("Engineer").build();}
    @Test void requestBudgetRotatesAcrossListingsAndCachesDisclosuresAndAbsentPay(){
        var properties=new JobSourceProperties();properties.setGreenhousePayRequestsPerRefresh(1);
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/example/jobs/1?pay_transparency=true")).andRespond(withSuccess("{\"id\":1,\"pay_input_ranges\":[{\"min_cents\":5000000,\"currency_type\":\"USD\"}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/example/jobs/2?pay_transparency=true")).andRespond(withSuccess("{\"id\":2,\"pay_input_ranges\":[]}",MediaType.APPLICATION_JSON));
        var enrichment=new GreenhousePayEnrichment(new ObjectMapper(),properties,builder.build(),Clock.fixed(Instant.parse("2026-10-20T00:00:00Z"),ZoneOffset.UTC));
        var first=List.of(job(1),job(2));enrichment.enrich(first);assertThat(first.getFirst().getSalaryDisplay()).isEqualTo("From USD 50,000 (period not specified)");assertThat(first.get(1).isCompensationChecked()).isFalse();
        var second=List.of(job(1),job(2));enrichment.enrich(second);assertThat(second).allMatch(Job::isCompensationChecked);
        var third=List.of(job(1),job(2));enrichment.enrich(third);assertThat(third.getFirst().getSalaryDisplay()).isEqualTo(first.getFirst().getSalaryDisplay());server.verify();
    }
    @Test void rateLimitStopsFurtherDetailRequestsWithoutClaimingPayWasAbsent(){
        var properties=new JobSourceProperties();var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://boards-api.greenhouse.io/v1/boards/example/jobs/1?pay_transparency=true")).andRespond(withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS));
        var enrichment=new GreenhousePayEnrichment(new ObjectMapper(),properties,builder.build(),Clock.systemUTC());var jobs=List.of(job(1),job(2));enrichment.enrich(jobs);enrichment.enrich(jobs);assertThat(jobs).noneMatch(Job::isCompensationChecked);server.verify();
    }
}
