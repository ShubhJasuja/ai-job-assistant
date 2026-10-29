package com.jobassistant.service;
import com.jobassistant.entity.Job;
import com.jobassistant.repository.*;
import com.jobassistant.ingestion.ManualJobIngestion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import java.time.LocalDateTime;
import java.util.List;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest @ActiveProfiles("test") @Import(JobSourceIngestionWriter.class)
class JobProvenanceTest {
    @org.springframework.boot.test.mock.mockito.MockBean JobIngestionLeaseStore leases;
    @Autowired JobSourceIngestionWriter writer;@Autowired JobRepository jobs;@Autowired JobOriginRepository origins;
    final String url="https://jobs.ashbyhq.com/employer/00000000-0000-0000-0000-000000000001/application";
    Job posting(String source,String id,String destination,String description){return Job.builder().source(source).sourceJobId(id).title("Finance analyst").company("Example").location("Hyderabad, India").description(description).applicationUrl(destination).build();}
    @Test void exactAtsPostingDeduplicatesAndKeepsSourceProvenanceAndAuthoritativeAvailability(){
        writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Authoritative full description")));
        writer.persist("rss",List.of(posting("rss","feed:1",url+"?utm_source=feed","Short summary")));
        assertThat(jobs.count()).isEqualTo(1);assertThat(origins.count()).isEqualTo(2);var job=jobs.findAll().getFirst();Long id=job.getId();
        assertThat(job.getDescription()).isEqualTo("Authoritative full description");
        var service=new JobService(jobs,new ManualJobIngestion(),new JobSkillNormalizer());
        assertThat(service.recentPage(null,null,null,null,null,true,null,0,24,null,new JobFeedFilters("rss",null,null,null)).items()).hasSize(1);
        assertThat(writer.deactivateNotSeenSince("rss",LocalDateTime.now().plusSeconds(1))).isZero();assertThat(jobs.findById(id).orElseThrow().getIsActive()).isTrue();
        writer.persist("rss",List.of(posting("rss","feed:1",url,"Still mirrored")));
        assertThat(writer.deactivateNotSeenSince("ashby",LocalDateTime.now().plusSeconds(1))).isEqualTo(1);assertThat(jobs.findById(id).orElseThrow().getIsActive()).isFalse();
        writer.persist("rss",List.of(posting("rss","feed:1",url,"Mirror must not reopen a closed employer posting")));assertThat(jobs.findById(id).orElseThrow().getIsActive()).isFalse();
        writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Reopened by employer")));assertThat(jobs.count()).isEqualTo(1);assertThat(jobs.findById(id).orElseThrow().getIsActive()).isTrue();
    }
    @Test void employerFeedReplacesMirrorMetadataWithoutLosingOrigin(){
        writer.persist("rss",List.of(posting("rss","feed:1",url,"Mirror")));Long id=jobs.findAll().getFirst().getId();
        writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Employer content")));
        assertThat(jobs.count()).isEqualTo(1);var job=jobs.findById(id).orElseThrow();assertThat(job.getSource()).isEqualTo("ashby");assertThat(job.getDescription()).isEqualTo("Employer content");assertThat(origins.count()).isEqualTo(2);
    }
    @Test void similarVacanciesAndGenericApplicationPagesAreNeverMerged(){
        String generic="https://example.test/careers/apply";
        writer.persist("rss",List.of(posting("rss","one",generic,"First vacancy"),posting("rss","two",generic,"Second vacancy")));
        assertThat(jobs.count()).isEqualTo(2);assertThat(CanonicalPostingKey.of(generic)).isNull();
        assertThat(CanonicalPostingKey.of("https://job-boards.greenhouse.io/employer/jobs/123?utm_source=x")).isEqualTo(CanonicalPostingKey.of("https://boards.greenhouse.io/employer/jobs/123"));
    }
    @Test void repeatObservationIsNotReportedAsAContentChange(){
        assertThat(writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Same"))).added()).isEqualTo(1);
        var again=writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Same")));assertThat(again.added()).isZero();assertThat(again.updated()).isZero();
        var changed=writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Changed")));assertThat(changed.updated()).isEqualTo(1);assertThat(jobs.count()).isEqualTo(1);
    }
    @Test void catalogSummaryCombinesObservedAndLegacyJobsForEachSource(){
        writer.persist("ashby",List.of(posting("ashby","employer:1",url,"Observed")));
        jobs.saveAndFlush(posting("ashby","legacy","https://example.test/jobs/legacy","Legacy"));
        var summary=jobs.sourceCatalogSummary();
        assertThat(summary).hasSize(1);
        assertThat(summary.getFirst()[0]).isEqualTo("ashby");
        assertThat(((Number)summary.getFirst()[1]).longValue()).isEqualTo(2);
    }
    @Test void unchangedSkillsKeepTheirPersistedRowsDuringRefresh(){
        Job first=posting("ashby","employer:skills",url,"Same");
        first.getJobSkills().add(com.jobassistant.entity.JobSkill.builder().job(first).skill_name("Accounting").build());
        writer.persist("ashby",List.of(first));jobs.flush();
        var before=jobs.findBySourceAndSourceJobId("ashby","employer:skills").orElseThrow().getJobSkills().getFirst().getId();
        Job next=posting("ashby","employer:skills",url,"Same");
        next.getJobSkills().add(com.jobassistant.entity.JobSkill.builder().job(next).skill_name("Accounting").build());
        writer.persist("ashby",List.of(next));jobs.flush();
        assertThat(jobs.findBySourceAndSourceJobId("ashby","employer:skills").orElseThrow().getJobSkills().getFirst().getId()).isEqualTo(before);
    }
    @Test void batchedObservationsRetainEveryOriginAndDoNotDuplicateRows(){
        var batch=java.util.stream.IntStream.range(0,205).mapToObj(i->posting("ashby","batch:"+i,"https://example.test/jobs/"+i,"Details "+i)).toList();
        assertThat(writer.persist("ashby",batch).added()).isEqualTo(205);
        assertThat(jobs.count()).isEqualTo(205);assertThat(origins.count()).isEqualTo(205);
        var refreshed=java.util.stream.IntStream.range(0,205).mapToObj(i->posting("ashby","batch:"+i,"https://example.test/jobs/"+i,"Details "+i)).toList();
        var result=writer.persist("ashby",refreshed);assertThat(result.added()).isZero();assertThat(result.updated()).isZero();
        assertThat(jobs.count()).isEqualTo(205);assertThat(origins.count()).isEqualTo(205);
        assertThat(writer.deactivatePartitionNotSeenSince("ashby","batch",LocalDateTime.now().plusSeconds(1))).isEqualTo(205);
    }
}
