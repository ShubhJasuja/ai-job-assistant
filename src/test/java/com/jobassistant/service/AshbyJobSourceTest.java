package com.jobassistant.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AshbyJobSourceTest {
    @Test void normalizesPublishedListedJobsWithoutInventingMissingFields(){
        var properties=new JobSourceProperties();properties.setAshbyBoards(List.of("example=Example Employer"));
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.ashbyhq.com/posting-api/job-board/example?includeCompensation=true")).andRespond(withSuccess("""
          {"jobs":[{"id":"1","title":"Finance Intern","location":"Bengaluru, India","workplaceType":"Hybrid","employmentType":"Intern","descriptionHtml":"<p>Invoice &amp; account review.</p>","applyUrl":"https://jobs.ashbyhq.com/example/1/apply","publishedAt":"2026-10-20T10:00:00Z","compensation":{"compensationTierSummary":"INR 20,000 / month"},"isListed":true},{"id":"hidden","title":"Private","isListed":false}]}
          """,MediaType.APPLICATION_JSON));
        var health=new JobSourceHealthRegistry();var source=new AshbyJobSource(properties,new JobSkillNormalizer(),new ObjectMapper(),health,builder.build());
        var result=source.fetchResult();assertThat(result.complete()).isTrue();assertThat(result.completePartitions()).containsExactly("example");
        assertThat(result.jobs()).hasSize(1);var job=result.jobs().getFirst();assertThat(job.getSourceJobId()).isEqualTo("example:1");
        assertThat(job.getEmploymentType()).isEqualTo("INTERNSHIP");assertThat(job.getRemoteStatus().name()).isEqualTo("HYBRID");
        assertThat(job.getDescription()).isEqualTo("Invoice & account review.");assertThat(job.getSalaryDisplay()).isEqualTo("INR 20,000 / month");assertThat(job.getExperienceLevel()).isNull();
        assertThat(job.getPostedDate()).hasToString("2026-10-20");assertThat(health.snapshot().get("ashby:example").lastSuccessAt()).isNotNull();server.verify();
    }
    @Test void malformedAndFailedBoardsNeverClaimCompleteRefresh(){
        var properties=new JobSourceProperties();properties.setAshbyBoards(List.of("bad=Bad"));var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.ashbyhq.com/posting-api/job-board/bad?includeCompensation=true")).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        var health=new JobSourceHealthRegistry();var result=new AshbyJobSource(properties,new JobSkillNormalizer(),new ObjectMapper(),health,builder.build()).fetchResult();
        assertThat(result.complete()).isFalse();assertThat(result.completePartitions()).isEmpty();assertThat(health.snapshot().get("ashby:bad").status()).isEqualTo("DOWN");server.verify();
    }
}
