package com.jobassistant.service.phase5;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * PostgreSQL Testcontainers integration test for Phase 5.
 * <p>
 * Uses a disposable PostgreSQL container with real Flyway migrations (V1..V11)
 * applied to a fresh database. This validates that every migration applies
 * cleanly against PostgreSQL — the H2-based tests cover entity/SQL dialect
 * behavior, but cannot prove the PostgreSQL-specific DDL.
 * <p>
 * Requires a Docker runtime. When Docker is unavailable the container
 * start fails (real environment blocker, not a false pass). Re-enable
 * by providing Docker (DOCKER_HOST / Docker Desktop).
 */
@Testcontainers
@SpringBootTest
@org.springframework.test.context.ActiveProfiles("test")
public class PostgresTestcontainerTest {
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.JobSourceIngestionWriter writer;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.JobRepository jobs;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.JobService jobService;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.CandidateProfileRepository profiles;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.WorkspaceItemRepository items;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.ProviderRequestBudget budgets;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.transaction.PlatformTransactionManager transactions;

    @Test void precisePublicationAndPayRoundTripThroughPostgresAndPublicProjection(){
        String fixture=java.util.UUID.randomUUID().toString();var instant=java.time.Instant.now().minusSeconds(600).truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        var job=jobs.saveAndFlush(com.jobassistant.entity.Job.builder().source("manual").sourceJobId(fixture).title("Intern").company(fixture).location("Bengaluru, India").postedDate(instant.atOffset(java.time.ZoneOffset.UTC).toLocalDate()).publishedAt(instant).publicationBasis("PUBLISHED").salaryDisplay("₹15,000/month").build());
        var stored=jobs.findById(job.getId()).orElseThrow();org.junit.jupiter.api.Assertions.assertEquals(instant,stored.getPublishedAt());
        var page=jobService.recentPage(null,fixture,"India",null,null,true,null,0,24,1);org.junit.jupiter.api.Assertions.assertEquals(1,page.totalElements());
        org.junit.jupiter.api.Assertions.assertEquals(instant,page.items().getFirst().getPublishedAt());org.junit.jupiter.api.Assertions.assertEquals("₹15,000/month",page.items().getFirst().getSalaryDisplay());
    }

    @Test void providerBudgetAndSoftDeleteRestoreUseRealPostgresMigrations(){
        String fixture=java.util.UUID.randomUUID().toString();
        budgets.reserve(fixture,1);org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,()->budgets.reserve(fixture,1));
        org.junit.jupiter.api.Assertions.assertEquals(1,budgets.used(fixture));
        var user=users.saveAndFlush(com.jobassistant.entity.User.builder().email(fixture+"@example.test").passwordHash("fixture").build());
        var item=new com.jobassistant.entity.WorkspaceItem();item.setUser(user);item.setKind(com.jobassistant.entity.WorkspaceItem.Kind.RESUME_VERSION);item.setTitle("Preserved template");item.setContent("Original evidence");item.setLatexSource("\\documentclass{article}");item.setDeletedAt(java.time.LocalDateTime.now());
        var saved=items.saveAndFlush(item);
        org.junit.jupiter.api.Assertions.assertTrue(items.findById(saved.getId()).isEmpty());
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{org.junit.jupiter.api.Assertions.assertEquals(0,items.restoreVersion(saved.getId(),-1L));org.junit.jupiter.api.Assertions.assertEquals(1,items.restoreVersion(saved.getId(),user.getId()));});
        var restored=items.findById(saved.getId()).orElseThrow();org.junit.jupiter.api.Assertions.assertEquals(saved.getLatexSource(),restored.getLatexSource());org.junit.jupiter.api.Assertions.assertEquals(1,restored.getRevision());
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void personalizedRankingIsDatabaseOrderedAndPrivateOnPostgres(){
        String fixture=java.util.UUID.randomUUID().toString();
        var user=users.saveAndFlush(com.jobassistant.entity.User.builder().email(fixture+"@example.test").passwordHash("fixture").build());
        var profile=com.jobassistant.entity.CandidateProfile.builder().user(user).preferredRoles("Accountant").build();
        profile.getSkills().add(com.jobassistant.entity.Skill.builder().profile(profile).name("Excel").build());profiles.saveAndFlush(profile);
        var old=com.jobassistant.entity.Job.builder().source("manual").sourceJobId(fixture+"old").title("Accountant").company(fixture).countryCode("IN").location("Basti").postedDate(java.time.LocalDate.now().minusDays(10)).build();
        new com.jobassistant.service.JobSkillNormalizer().apply(old,java.util.List.of("Excel"),old.getTitle(),"");jobs.saveAndFlush(old);
        var fresh=jobs.saveAndFlush(com.jobassistant.entity.Job.builder().source("manual").sourceJobId(fixture+"new").title("Sales").company(fixture).location("Hyderabad, Pakistan").countryCode("PK").postedDate(java.time.LocalDate.now()).build());
        var filters=new com.jobassistant.service.JobFeedFilters(null,null,null,null,"RELEVANCE");
        org.junit.jupiter.api.Assertions.assertEquals(old.getId(),jobService.pageEntities(null,fixture,null,null,null,true,null,0,1,null,user.getId(),"ALL",filters).getContent().getFirst().getId());
        org.junit.jupiter.api.Assertions.assertEquals(fresh.getId(),jobService.pageEntities(null,fixture,null,null,null,true,null,0,1,null,null,"ALL",filters).getContent().getFirst().getId());
        org.junit.jupiter.api.Assertions.assertEquals(1,jobService.recentPage(null,fixture,"India",null,null,true,null,0,24,null).totalElements());
    }

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")
        .withDatabaseName("testdb")
        .withUsername("sa")
        .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.PostgreSQLDialect");
    }

    @Test
    public void postgresContainerStartsAndMigrationsApply() {
        // Context loads => Flyway V1..V11 applied to fresh PostgreSQL DB.
    }

    @Test void completeAndPartitionRefreshReconcileOriginsWithPostgresParameterTypes(){
        String board="fixture"+java.util.UUID.randomUUID().toString().replace("-","");
        var posting=com.jobassistant.entity.Job.builder().source("ashby").sourceJobId(board+":one").title("Fixture analyst").company("Owned fixture").location("India").employmentType("Full Time Employee").applicationUrl("https://example.test/jobs/one").build();
        writer.persist("ashby",java.util.List.of(posting));
        Long id=jobs.findBySourceAndSourceJobId("ashby",board+":one").orElseThrow().getId();
        org.assertj.core.api.Assertions.assertThat(jobService.searchPage(null,"Owned fixture","India",null,"FULL_TIME",true,null,0,24).items()).extracting(com.jobassistant.dto.JobResponse::getId).contains(id);
        org.assertj.core.api.Assertions.assertThat(writer.deactivatePartitionNotSeenSince("ashby",board,java.time.LocalDateTime.now().plusSeconds(1))).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jobs.findById(id).orElseThrow().getIsActive()).isFalse();
        writer.persist("ashby",java.util.List.of(posting));
        org.assertj.core.api.Assertions.assertThat(writer.deactivateNotSeenSince("ashby",java.time.LocalDateTime.now().plusSeconds(1))).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jobs.findById(id).orElseThrow().getIsActive()).isFalse();
    }
}
