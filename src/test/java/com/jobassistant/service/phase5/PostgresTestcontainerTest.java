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
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
public class PostgresTestcontainerTest {
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.ResumeDraftService resumeDrafts;

    @Test void concurrentTailoringReusesOneDraftAndANewOriginalRevisionGetsANewDraft() throws Exception {
        var user = users.saveAndFlush(com.jobassistant.entity.User.builder()
            .email("draft-" + java.util.UUID.randomUUID() + "@example.test").passwordHash("fixture").build());
        var resume = privateResumes.saveAndFlush(com.jobassistant.entity.Resume.builder()
            .user(user).title("Fixture resume").content("- Created Java services and utilized PostgreSQL.").format("TEXT").isBase(true).build());
        var request = new com.jobassistant.service.ResumeDraftService.Request("Backend draft",
            "Required Java services and PostgreSQL experience.", com.jobassistant.service.ResumeDraftService.Method.LOCAL, false);
        java.util.concurrent.Callable<Long> tailor = () -> {
            var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
            context.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(user.getEmail(), null));
            try { return resumeDrafts.generate(resume.getId(), request).draft().id(); }
            finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
        };
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> {start.await(); return tailor.call();});
            var second = pool.submit(() -> {start.await(); return tailor.call();});
            start.countDown();
            long id = first.get(15, java.util.concurrent.TimeUnit.SECONDS);
            org.junit.jupiter.api.Assertions.assertEquals(id, second.get(15, java.util.concurrent.TimeUnit.SECONDS));
            org.junit.jupiter.api.Assertions.assertEquals(id, tailor.call());
            org.junit.jupiter.api.Assertions.assertEquals(1, items.findByUserIdOrderByUpdatedAtDesc(user.getId()).size());
            resume.setContent("- Created Java inventory services and utilized PostgreSQL.");
            privateResumes.saveAndFlush(resume);
            org.junit.jupiter.api.Assertions.assertNotEquals(id, tailor.call());
        }
    }

    @Test void expiredPostingsAreExcludedFromActivePagesAndUnavailableById() {
        String source = "deadline-" + java.util.UUID.randomUUID();
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var expired = jobs.saveAndFlush(com.jobassistant.entity.Job.builder().source(source).sourceJobId("expired")
            .title("Expired fixture").company("Owned deadline fixture").location("India").deadline(today.minusDays(1))
            .applicationUrl("https://example.test/jobs/expired").build());
        var dueToday = jobs.saveAndFlush(com.jobassistant.entity.Job.builder().source(source).sourceJobId("today")
            .title("Due today fixture").company("Owned deadline fixture").location("India").deadline(today)
            .applicationUrl("https://example.test/jobs/today").build());
        var active = jobService.searchPage(null, "Owned deadline fixture", null, null, null, true, null, 0, 24);
        org.assertj.core.api.Assertions.assertThat(active.items()).extracting(com.jobassistant.dto.JobResponse::getId).containsExactly(dueToday.getId());
        var closed = jobService.searchPage(null, "Owned deadline fixture", null, null, null, false, null, 0, 24);
        org.assertj.core.api.Assertions.assertThat(closed.items()).extracting(com.jobassistant.dto.JobResponse::getId).containsExactly(expired.getId());
        org.assertj.core.api.Assertions.assertThat(closed.items().getFirst().getApplicationCapability()).isEqualTo("UNAVAILABLE");
        org.assertj.core.api.Assertions.assertThat(jobService.searchSuggestions("Expired fixture","keyword")).isEmpty();
        org.assertj.core.api.Assertions.assertThat(jobService.searchSuggestions("Due today fixture","keyword")).isNotEmpty();
        org.assertj.core.api.Assertions.assertThat(jobs.findById(expired.getId()).orElseThrow().getIsActive()).isTrue();
    }
    @Test void retainedPdfMigrationStoresByteaExportsItPrivatelyAndCascadesOnResumeDeletion()throws Exception{
        var user=users.saveAndFlush(com.jobassistant.entity.User.builder().email("retained-pdf-"+java.util.UUID.randomUUID()+"@example.test").passwordHash("fixture").build());
        byte[] bytes="synthetic retained PDF storage fixture".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var resume=privateResumes.saveAndFlush(com.jobassistant.entity.Resume.builder().user(user).title("Private PDF fixture").content("Verified text").originalPdfContentHash(com.jobassistant.service.OriginalResumePdf.hash("Verified text")).originalPdfSha256(com.jobassistant.service.OriginalResumePdf.hash(bytes)).originalPdfPages(1).isBase(true).build());
        db.update("insert into resume_original_pdfs(resume_id,bytes) values (?,?)",resume.getId(),bytes);
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("select bytes from resume_original_pdfs where resume_id=?",byte[].class,resume.getId())).isEqualTo(bytes);
        var output=new java.io.ByteArrayOutputStream();accountData.export(user.getId(),output);boolean found=false;
        try(var zip=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(output.toByteArray()))){java.util.zip.ZipEntry entry;while((entry=zip.getNextEntry())!=null)if(entry.getName().equals("resume_original_pdfs.ndjson")){var row=new com.fasterxml.jackson.databind.ObjectMapper().readTree(zip.readAllBytes());org.assertj.core.api.Assertions.assertThat(row.get("bytes").binaryValue()).isEqualTo(bytes);found=true;}}
        org.assertj.core.api.Assertions.assertThat(found).isTrue();db.update("delete from resumes where id=?",resume.getId());org.assertj.core.api.Assertions.assertThat(db.queryForObject("select count(*) from resume_original_pdfs where resume_id=?",Integer.class,resume.getId())).isZero();
    }
    @Test void realMultiLocationFieldsPersistWithoutTruncationAndOversizedRowsDoNotRollBackValidListings(){
        String source="location-"+java.util.UUID.randomUUID(),location="Remote - Delhi, India; ".repeat(25);
        var valid=com.jobassistant.entity.Job.builder().sourceJobId("board:1").title("Owned location fixture").company("Fixture").location(location).build();
        var invalid=com.jobassistant.entity.Job.builder().sourceJobId("board:2").title("Oversized location fixture").company("Fixture").location("x".repeat(4001)).build();
        var result=writer.persist(source,java.util.List.of(valid,invalid));org.assertj.core.api.Assertions.assertThat(result.added()).isEqualTo(1);org.assertj.core.api.Assertions.assertThat(result.skipped()).isEqualTo(1);org.assertj.core.api.Assertions.assertThat(result.successful()).isFalse();org.assertj.core.api.Assertions.assertThat(jobs.findBySourceAndSourceJobId(source,"board:1").orElseThrow().getLocation()).isEqualTo(location);
    }
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.JobIngestionLeaseStore ingestion;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.JobRefreshQueue refreshQueue;
    @Test void ingestionOwnershipSurvivesProcessesAndExpiredWorkersCannotWriteOrFinish(){
        String source="lease-fixture-"+java.util.UUID.randomUUID();var first=ingestion.claim(source,false).orElseThrow();org.assertj.core.api.Assertions.assertThat(ingestion.claim(source,false)).isEmpty();
        db.update("UPDATE job_ingestion_leases SET lease_until=clock_timestamp()-INTERVAL '1 second' WHERE source=?",source);var next=ingestion.claim(source,false).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(ingestion.renew(first)).isFalse();org.assertj.core.api.Assertions.assertThat(ingestion.finish(first,"UP",1,60000)).isFalse();
        var incoming=com.jobassistant.entity.Job.builder().title("Private fixture role").company("Owned inventory fixture").location("India").sourceJobId("board:1").build();
        org.assertj.core.api.Assertions.assertThatThrownBy(()->writer.persistFenced(first,java.util.List.of(incoming))).isInstanceOf(com.jobassistant.service.JobIngestionLeaseStore.Lost.class);
        org.assertj.core.api.Assertions.assertThat(writer.persistFenced(next,java.util.List.of(incoming)).added()).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(ingestion.finish(next,"UP",50,60000)).isTrue();org.assertj.core.api.Assertions.assertThat(ingestion.claim(source,true)).isEmpty();
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT fetched FROM job_ingestion_leases WHERE source=?",Integer.class,source)).isEqualTo(1);
    }
    @Test void concurrentProviderBatchesDeduplicateTheSameAuthoritativeUrl()throws Exception{
        String board="owned-"+java.util.UUID.randomUUID();var one=ingestion.claim("first-"+board,false).orElseThrow();var two=ingestion.claim("second-"+board,false).orElseThrow();String url="https://job-boards.greenhouse.io/"+board+"/jobs/123";
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
            var writes=java.util.List.of(one,two).stream().map(lease->pool.submit(()->{start.await();return writer.persistFenced(lease,java.util.List.of(com.jobassistant.entity.Job.builder().title("Owned role").company("Owned employer").location("India").sourceJobId("board:1").applicationUrl(url).build()));})).toList();start.countDown();
            for(var write:writes)org.assertj.core.api.Assertions.assertThat(write.get(15,java.util.concurrent.TimeUnit.SECONDS).successful()).isTrue();
        }
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM jobs WHERE application_url=?",Integer.class,url)).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM job_origins WHERE application_url=?",Integer.class,url)).isEqualTo(2);
    }
    @Test void aFailedLaterBoardKeepsCommittedJobsVisibleAndCannotCloseUnseenListings(){
        String source="stream-"+java.util.UUID.randomUUID();var old=jobs.saveAndFlush(com.jobassistant.entity.Job.builder().source(source).sourceJobId("old:1").title("Still unverified").company("Fixture").location("India").build());
        var connector=new com.jobassistant.service.JobSource(){public String getSourceName(){return source;}public java.util.List<com.jobassistant.entity.Job> fetch(){throw new AssertionError("Must use incremental collection");}public com.jobassistant.service.JobSourceFetchResult fetchIncrementally(java.util.function.Consumer<java.util.List<com.jobassistant.entity.Job>> sink){sink.accept(java.util.stream.IntStream.range(0,301).mapToObj(index->com.jobassistant.entity.Job.builder().sourceJobId("board:"+index).title("Owned role "+index).company("Fixture").location("India").build()).toList());org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM jobs WHERE source=?",Integer.class,source)).isEqualTo(302);throw new IllegalStateException("Later board unavailable");}};
        var refresh=new com.jobassistant.service.JobRefreshService(java.util.List.of(connector),writer,new com.jobassistant.service.JobSourceHealthRegistry());refresh.configureLeases(ingestion);
        var result=refresh.refresh();org.assertj.core.api.Assertions.assertThat(result.added()).isEqualTo(301);org.assertj.core.api.Assertions.assertThat(result.sources().getFirst().successful()).isFalse();org.assertj.core.api.Assertions.assertThat(jobs.findById(old.getId()).orElseThrow().getIsActive()).isTrue();
    }
    @Test void queuedRefreshRecoveryIsSingleOwnerAndOldCompletionCannotOverwriteTheNewWorker(){
        var owner=users.saveAndFlush(com.jobassistant.entity.User.builder().email("queue-"+java.util.UUID.randomUUID()+"@example.test").passwordHash("fixture").build());
        var requested=refreshQueue.request(owner.getId());org.assertj.core.api.Assertions.assertThat(refreshQueue.request(owner.getId()).requestId()).isEqualTo(requested.requestId());var first=refreshQueue.claim().orElseThrow();org.assertj.core.api.Assertions.assertThat(refreshQueue.claim()).isEmpty();
        db.update("UPDATE job_refresh_request SET lease_until=clock_timestamp()-INTERVAL '1 second' WHERE id=1");var next=refreshQueue.claim().orElseThrow();var summary=new com.jobassistant.dto.JobRefreshSummary(1,1,0,0,java.util.List.of());
        refreshQueue.finish(first,summary,false);org.assertj.core.api.Assertions.assertThat(refreshQueue.status().state()).isEqualTo("RUNNING");refreshQueue.finish(next,summary,false);org.assertj.core.api.Assertions.assertThat(refreshQueue.status().summary().added()).isEqualTo(1);org.assertj.core.api.Assertions.assertThat(refreshQueue.status().state()).isEqualTo("SUCCEEDED");
    }
    @Test void manualRefreshJoinsTheSameAutomaticRequestInsteadOfSchedulingAnotherInventoryPass(){
        refreshQueue.scheduleDue();var automatic=refreshQueue.status();var joined=refreshQueue.request(null);org.assertj.core.api.Assertions.assertThat(joined.requestId()).isEqualTo(automatic.requestId());
        var claim=refreshQueue.claim().orElseThrow();org.assertj.core.api.Assertions.assertThat(claim.dueOnly()).isTrue();org.assertj.core.api.Assertions.assertThat(refreshQueue.request(null).requestId()).isEqualTo(claim.requestId());refreshQueue.finish(claim,new com.jobassistant.dto.JobRefreshSummary(0,0,0,0,java.util.List.of()),false);
    }
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.ApplicationService applicationService;
    @Test void inventoryLocksSerializePayWithoutBlockingApplicationForeignKeys()throws Exception{
        resetQueue();var job=queued("IN");
        var owner=users.saveAndFlush(com.jobassistant.entity.User.builder().email("feed-lock-"+java.util.UUID.randomUUID()+"@example.test").passwordHash("fixture").build());
        var pool=java.util.concurrent.Executors.newSingleThreadExecutor();
        try{
            new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{
                writer.persist("greenhouse",java.util.List.of(com.jobassistant.entity.Job.builder().source("greenhouse").sourceJobId(job.getSourceJobId()).title(job.getTitle()).company(job.getCompany()).location("India").description("Updated during the inventory transaction").build()));
                var save=pool.submit(()->applicationService.create(job.getId(),owner.getId()).getId());
                try{org.junit.jupiter.api.Assertions.assertNotNull(save.get(5,java.util.concurrent.TimeUnit.SECONDS));}
                catch(Exception e){throw new IllegalStateException("Inventory must not block a candidate application",e);}
            });
        }finally{pool.shutdownNow();pool.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS);}
    }
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.AccountDataService accountData;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.security.crypto.password.PasswordEncoder passwords;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.ResumeRepository privateResumes;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.JobSourceIngestionWriter writer;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.JobRepository jobs;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.JobService jobService;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.UserRepository users;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.CandidateProfileRepository profiles;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.repository.WorkspaceItemRepository items;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.ProviderRequestBudget budgets;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.CompensationTaskStore compensation;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @org.springframework.beans.factory.annotation.Autowired com.jobassistant.service.AuthSessionService accountSessions;
    @Test void refreshRotationAndReplayAreDurableOnPostgres(){
        var user=users.saveAndFlush(com.jobassistant.entity.User.builder().email("session-"+java.util.UUID.randomUUID()+"@example.test").passwordHash("fixture").build());
        var first=accountSessions.issue(user);var next=accountSessions.refresh(first.getRefreshToken());
        org.junit.jupiter.api.Assertions.assertNotNull(next);org.junit.jupiter.api.Assertions.assertTrue(accountSessions.accepts(next.getAccessToken(),user.getEmail()));
        org.junit.jupiter.api.Assertions.assertNull(accountSessions.refresh(first.getRefreshToken()));
        org.junit.jupiter.api.Assertions.assertFalse(accountSessions.accepts(next.getAccessToken(),user.getEmail()));
        var another=accountSessions.issue(user);accountSessions.logoutAll(user.getId());org.junit.jupiter.api.Assertions.assertFalse(accountSessions.accepts(another.getAccessToken(),user.getEmail()));
    }
    @Test void privateArchiveAndDeletionRespectPostgresForeignKeysAndOtherOwners()throws Exception{
        String email="data-"+java.util.UUID.randomUUID()+"@example.test";
        var owner=users.saveAndFlush(com.jobassistant.entity.User.builder().email(email).passwordHash(passwords.encode("Fixture-Privacy-Password1")).build());
        var other=users.saveAndFlush(com.jobassistant.entity.User.builder().email("other-"+email).passwordHash("fixture").build());
        profiles.saveAndFlush(com.jobassistant.entity.CandidateProfile.builder().user(owner).summary("Private profile").build());
        var original=privateResumes.saveAndFlush(com.jobassistant.entity.Resume.builder().user(owner).title("Private resume").content("Private stored evidence").isBase(true).build());
        privateResumes.saveAndFlush(com.jobassistant.entity.Resume.builder().user(owner).baseResume(original).title("Private version").content("Private derived evidence").isBase(false).build());
        var untouched=privateResumes.saveAndFlush(com.jobassistant.entity.Resume.builder().user(other).title("Other owner").content("Other stored evidence").isBase(true).build());
        db.update("INSERT INTO application_identities(user_id,full_name,email,details_json,confirmed_skills_json,default_resume_id,updated_at) VALUES(?,?,?,?,?,?,CURRENT_TIMESTAMP)",owner.getId(),"Private application identity",email,"{}","[]",original.getId());
        db.update("INSERT INTO application_identities(user_id,full_name,email,details_json,confirmed_skills_json,default_resume_id,updated_at) VALUES(?,?,?,?,?,?,CURRENT_TIMESTAMP)",other.getId(),"Other application identity","other-"+email,"{}","[]",untouched.getId());
        for(var candidate:java.util.List.of(owner,other)){db.update("INSERT INTO notification_preferences(user_id,frequency,reminders,time_zone,next_run_at,next_search_at) VALUES(?,'OFF',false,'UTC',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",candidate.getId());db.update("INSERT INTO notification_deliveries(id,user_id,event_key,created_at) VALUES(?,?,?,CURRENT_TIMESTAMP)",java.util.UUID.randomUUID().toString(),candidate.getId(),"privacy-fixture");}
        for(var candidate:java.util.List.of(owner,other))db.update("INSERT INTO browser_autofill_exports(id,user_id,resume_id,profile_revision,resume_revision,payload_hash,destination_hash,destination_host,destination_path,created_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",java.util.UUID.randomUUID().toString(),candidate.getId(),candidate==owner?original.getId():untouched.getId(),0,0,"a".repeat(64),"b".repeat(64),"job-boards.greenhouse.io","/owned/jobs/123");
        for(var candidate:java.util.List.of(owner,other)){db.update("INSERT INTO product_insight_preferences(user_id,enabled,updated_at) VALUES(?,true,CURRENT_TIMESTAMP)",candidate.getId());db.update("INSERT INTO product_usage_events(id,user_id,kind,event_day) VALUES(?,?,'VISIT',CURRENT_DATE)",java.util.UUID.randomUUID().toString(),candidate.getId());db.update("INSERT INTO product_feedback(id,user_id,category,message,created_at) VALUES(?,?,'BUG',?,CURRENT_TIMESTAMP)",java.util.UUID.randomUUID().toString(),candidate.getId(),"private-feedback-"+candidate.getId());}
        var bytes=new java.io.ByteArrayOutputStream();accountData.export(owner.getId(),bytes);
        org.assertj.core.api.Assertions.assertThat(bytes.size()).isPositive();long sharedJobs=jobs.count();
        try(var zip=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))){var archive=new java.util.HashMap<String,String>();for(java.util.zip.ZipEntry entry;(entry=zip.getNextEntry())!=null;)archive.put(entry.getName(),new String(zip.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));for(String name:java.util.List.of("browser_autofill_exports","product_insight_preferences","product_usage_events","product_feedback"))org.assertj.core.api.Assertions.assertThat(archive.get(name+".ndjson")).contains("\"user_id\":"+owner.getId()).doesNotContain("\"user_id\":"+other.getId());org.assertj.core.api.Assertions.assertThat(archive.get("product_feedback.ndjson")).contains("private-feedback-"+owner.getId()).doesNotContain("private-feedback-"+other.getId());}
        accountData.delete(owner.getId(),"Fixture-Privacy-Password1","DELETE MY ACCOUNT");
        org.assertj.core.api.Assertions.assertThat(users.existsById(owner.getId())).isFalse();
        org.assertj.core.api.Assertions.assertThat(privateResumes.existsById(untouched.getId())).isTrue();
        org.assertj.core.api.Assertions.assertThat(users.existsById(other.getId())).isTrue();
        org.assertj.core.api.Assertions.assertThat(jobs.count()).isEqualTo(sharedJobs);
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM application_identities WHERE user_id=?",Integer.class,owner.getId())).isZero();
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM application_identities WHERE user_id=?",Integer.class,other.getId())).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM notification_deliveries WHERE user_id=?",Integer.class,owner.getId())).isZero();
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM notification_preferences WHERE user_id=?",Integer.class,other.getId())).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM browser_autofill_exports WHERE user_id=?",Integer.class,owner.getId())).isZero();
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM browser_autofill_exports WHERE user_id=?",Integer.class,other.getId())).isEqualTo(1);
        for(String table:java.util.List.of("product_insight_preferences","product_usage_events","product_feedback")){org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM "+table+" WHERE user_id=?",Integer.class,owner.getId())).isZero();org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT count(*) FROM "+table+" WHERE user_id=?",Integer.class,other.getId())).isEqualTo(1);}
    }

    private com.jobassistant.entity.Job queued(String country){
        var job=jobs.saveAndFlush(com.jobassistant.entity.Job.builder().source("greenhouse").sourceJobId("fixture:"+Math.abs(java.util.UUID.randomUUID().getMostSignificantBits())).title("Analyst").company("Queue fixture").location(country).countryCode(country).description("Original description").build());
        compensation.enqueue(job);return job;
    }
    private void resetQueue(){
        // Only this disposable Testcontainers database; never the development catalog.
        db.update("UPDATE job_compensation_tasks SET next_attempt_at=CURRENT_TIMESTAMP+INTERVAL '30 days'");
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP-INTERVAL '1 second',requests_used=0,request_day=CURRENT_DATE");
    }
    @Test void concurrentCompensationClaimsReserveOneSharedSlotAndIngestionRollbackLeavesNoTask() throws Exception {
        resetQueue();queued("IN");queued("IN");
        var start=new java.util.concurrent.CountDownLatch(1);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
            var one=pool.submit(()->{start.await();return compensation.claim();});
            var two=pool.submit(()->{start.await();return compensation.claim();});start.countDown();
            int claims=(one.get(10,java.util.concurrent.TimeUnit.SECONDS).isPresent()?1:0)+(two.get(10,java.util.concurrent.TimeUnit.SECONDS).isPresent()?1:0);
            org.junit.jupiter.api.Assertions.assertEquals(1,claims);
        }
        String id="rollback:"+Math.abs(java.util.UUID.randomUUID().getMostSignificantBits());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,()->new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{
            writer.persist("greenhouse",java.util.List.of(com.jobassistant.entity.Job.builder().source("greenhouse").sourceJobId(id).title("Analyst").company("Rollback fixture").location("India").build()));
            throw new IllegalStateException("Fixture rollback");
        }));
        org.junit.jupiter.api.Assertions.assertTrue(jobs.findBySourceAndSourceJobId("greenhouse",id).isEmpty());
        org.junit.jupiter.api.Assertions.assertEquals(0,db.queryForObject("SELECT count(*) FROM job_compensation_tasks WHERE source_job_id=?",Integer.class,id));
    }
    @Test void compensationQueuePrioritizesIndiaPersistsNegativeCacheAndEnforcesDailyBudget(){
        resetQueue();var overseas=queued("US");var india=queued("IN");
        var task=compensation.claim().orElseThrow();org.junit.jupiter.api.Assertions.assertEquals(india.getId(),task.jobId());
        org.junit.jupiter.api.Assertions.assertTrue(compensation.claim().isEmpty());
        compensation.complete(task,new com.jobassistant.service.GreenhousePayEnrichment.Detail(null,true,"NOT_DISCLOSED",null));
        org.junit.jupiter.api.Assertions.assertTrue(db.queryForObject("SELECT next_attempt_at>CURRENT_TIMESTAMP+INTERVAL '23 hours' FROM job_compensation_tasks WHERE job_id=?",Boolean.class,india.getId()));
        compensation.enqueue(india);org.junit.jupiter.api.Assertions.assertEquals(1,db.queryForObject("SELECT attempts FROM job_compensation_tasks WHERE job_id=?",Integer.class,india.getId()));
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP-INTERVAL '1 second',requests_used=500");
        org.junit.jupiter.api.Assertions.assertTrue(compensation.claim().isEmpty());
        db.update("UPDATE job_compensation_limits SET request_day=CURRENT_DATE-1");
        org.junit.jupiter.api.Assertions.assertEquals(overseas.getId(),compensation.claim().orElseThrow().jobId());
        org.junit.jupiter.api.Assertions.assertEquals(1,db.queryForObject("SELECT requests_used FROM job_compensation_limits",Integer.class));
    }
    @Test void compensationCannotApplyStaleLeaseOrChangedDescriptionAndPersistsRateLimit(){
        resetQueue();var job=queued("IN");var old=compensation.claim().orElseThrow();
        job.setDescription("Changed without source timestamp");jobs.saveAndFlush(job);compensation.enqueue(job);
        compensation.complete(old,new com.jobassistant.service.GreenhousePayEnrichment.Detail("INR 100/year",true,"DISCLOSED",null));
        org.junit.jupiter.api.Assertions.assertNull(jobs.findById(job.getId()).orElseThrow().getSalaryDisplay());
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP-INTERVAL '1 second'");
        var fresh=compensation.claim().orElseThrow();compensation.complete(fresh,new com.jobassistant.service.GreenhousePayEnrichment.Detail(null,false,"RATE_LIMITED",java.time.Duration.ofHours(2)));
        org.junit.jupiter.api.Assertions.assertTrue(db.queryForObject("SELECT next_request_at>CURRENT_TIMESTAMP+INTERVAL '119 minutes' FROM job_compensation_limits",Boolean.class));
        org.junit.jupiter.api.Assertions.assertNull(db.queryForObject("SELECT checked_at FROM job_compensation_tasks WHERE job_id=?",java.sql.Timestamp.class,job.getId()));
    }
    @Test void expiredCompensationLeaseIsRecoverableAndOldWorkerCannotOverwriteNewResult(){
        resetQueue();var job=queued("IN");var old=compensation.claim().orElseThrow();
        db.update("UPDATE job_compensation_tasks SET lease_until=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE job_id=?",job.getId());
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP-INTERVAL '1 second'");
        var fresh=compensation.claim().orElseThrow();compensation.complete(old,new com.jobassistant.service.GreenhousePayEnrichment.Detail("OLD",true,"DISCLOSED",null));
        compensation.complete(fresh,new com.jobassistant.service.GreenhousePayEnrichment.Detail("INR 20,000/month",true,"DISCLOSED",null));
        org.junit.jupiter.api.Assertions.assertEquals("INR 20,000/month",jobs.findById(job.getId()).orElseThrow().getSalaryDisplay());
    }
    @Test void inventoryRetainsWorkerPayAndResetsEvidenceWhenDescriptionChanges(){
        resetQueue();var job=queued("IN");var task=compensation.claim().orElseThrow();
        compensation.complete(task,new com.jobassistant.service.GreenhousePayEnrichment.Detail("INR 20,000/month",true,"DISCLOSED",null));
        var incoming=com.jobassistant.entity.Job.builder().source("greenhouse").sourceJobId(job.getSourceJobId()).title("Analyst").company("Queue fixture").location("IN").description("Original description").build();
        writer.persist("greenhouse",java.util.List.of(incoming));
        var unchanged=jobs.findById(job.getId()).orElseThrow();org.junit.jupiter.api.Assertions.assertEquals("INR 20,000/month",unchanged.getSalaryDisplay());org.junit.jupiter.api.Assertions.assertNotNull(unchanged.getCompensationCheckedAt());
        incoming.setDescription("Changed employer description");writer.persist("greenhouse",java.util.List.of(incoming));
        var changed=jobs.findById(job.getId()).orElseThrow();org.junit.jupiter.api.Assertions.assertNull(changed.getSalaryDisplay());org.junit.jupiter.api.Assertions.assertNull(changed.getCompensationCheckedAt());
        org.junit.jupiter.api.Assertions.assertTrue(db.queryForObject("SELECT next_attempt_at<=CURRENT_TIMESTAMP AND checked_at IS NULL FROM job_compensation_tasks WHERE job_id=?",Boolean.class,job.getId()));
    }
    @Test void positiveDetailEvidenceBecomesEligibleAgainAndWithdrawnPayIsCleared(){
        resetQueue();var job=queued("IN");var first=compensation.claim().orElseThrow();
        compensation.complete(first,new com.jobassistant.service.GreenhousePayEnrichment.Detail("INR 20,000/month",true,"DISCLOSED",null));
        db.update("UPDATE job_compensation_tasks SET next_attempt_at=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE job_id=?",job.getId());
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP-INTERVAL '1 second'");
        var recheck=compensation.claim().orElseThrow();org.junit.jupiter.api.Assertions.assertEquals(job.getId(),recheck.jobId());
        compensation.complete(recheck,new com.jobassistant.service.GreenhousePayEnrichment.Detail(null,true,"NOT_DISCLOSED",null));
        var stored=jobs.findById(job.getId()).orElseThrow();org.junit.jupiter.api.Assertions.assertNull(stored.getSalaryDisplay());org.junit.jupiter.api.Assertions.assertNotNull(stored.getCompensationCheckedAt());
    }
    @Test void currentInventoryDisclosureTakesPrecedenceOverAnOlderDetailObservation(){
        resetQueue();var job=queued("IN");var first=compensation.claim().orElseThrow();
        compensation.complete(first,new com.jobassistant.service.GreenhousePayEnrichment.Detail("INR 20,000/month",true,"DISCLOSED",null));
        var incoming=com.jobassistant.entity.Job.builder().source("greenhouse").sourceJobId(job.getSourceJobId()).title("Analyst").company("Queue fixture").location("IN").description("Original description").salaryDisplay("INR 30,000/month").build();
        writer.persist("greenhouse",java.util.List.of(incoming));
        db.update("UPDATE job_compensation_tasks SET next_attempt_at=CURRENT_TIMESTAMP-INTERVAL '1 second' WHERE job_id=?",job.getId());
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP-INTERVAL '1 second'");
        org.junit.jupiter.api.Assertions.assertTrue(compensation.claim().isEmpty());
        var stored=jobs.findById(job.getId()).orElseThrow();org.junit.jupiter.api.Assertions.assertEquals("INR 30,000/month",stored.getSalaryDisplay());
    }
    @Test void aLeaseThatExpiresWhileCompletionWaitsForTheInventoryLockCannotApply() throws Exception {
        resetQueue();var job=queued("IN");var task=compensation.claim().orElseThrow();
        try(var pool=java.util.concurrent.Executors.newSingleThreadExecutor()){
            var started=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<?>> completion=new java.util.concurrent.atomic.AtomicReference<>();
            new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{
                db.queryForList("SELECT id FROM jobs WHERE id=? FOR UPDATE",Long.class,job.getId());
                completion.set(pool.submit(()->{started.countDown();compensation.complete(task,new com.jobassistant.service.GreenhousePayEnrichment.Detail("INR 20,000/month",true,"DISCLOSED",null));}));
                try{if(!started.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IllegalStateException("Completion never started");}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
                // The blocked completion transaction has already started; expiry is committed independently.
                long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
                while(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM pg_stat_activity WHERE wait_event_type='Lock' AND query LIKE 'SELECT id FROM jobs WHERE id=%FOR NO KEY UPDATE')",Boolean.class))){
                    if(System.nanoTime()>deadline)throw new IllegalStateException("Completion did not wait for the job lock");
                    db.execute("SELECT pg_stat_clear_snapshot()");
                    java.util.concurrent.locks.LockSupport.parkNanos(java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(10));
                }
                var outside=new org.springframework.transaction.support.TransactionTemplate(transactions);outside.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                outside.executeWithoutResult(other->db.update("UPDATE job_compensation_tasks SET lease_until=clock_timestamp()-INTERVAL '1 millisecond' WHERE job_id=?",job.getId()));
            });
            completion.get().get(10,java.util.concurrent.TimeUnit.SECONDS);
        }
        org.junit.jupiter.api.Assertions.assertNull(jobs.findById(job.getId()).orElseThrow().getSalaryDisplay());
    }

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

    @Test @org.springframework.transaction.annotation.Transactional
    void alertFiltersAndNativeReminderDeduplicationUseBoundedPostgresQueries(){
        String company="Alert "+java.util.UUID.randomUUID();var user=users.saveAndFlush(com.jobassistant.entity.User.builder().email(java.util.UUID.randomUUID()+"@example.test").passwordHash("fixture").build());
        var ids=new java.util.ArrayList<Long>();
        for(int n=0;n<23;n++){var job=com.jobassistant.entity.Job.builder().title("Accountant "+n).company(company).location("India").source("manual").sourceJobId(java.util.UUID.randomUUID().toString()).employmentType("FULL_TIME").remoteStatus(com.jobassistant.enums.RemoteStatus.HYBRID).experienceLevel("ENTRY_LEVEL").salaryDisplay(n==22?null:"INR 8–10 LPA").publicationBasis("PUBLISHED").publishedAt(java.time.Instant.now()).postedDate(java.time.LocalDate.now()).applicationUrl("https://example.com/careers/accountant").build();new com.jobassistant.service.JobSkillNormalizer().apply(job,java.util.List.of("Excel"),job.getTitle(),"");ids.add(jobs.saveAndFlush(job).getId());}
        var search=new com.jobassistant.service.SavedJobSearch("Accountant",company,"India","Excel",true,"FULL_TIME",7,new com.jobassistant.service.JobFeedFilters("manual","HYBRID","ENTRY_LEVEL","EXTERNAL_APPLY","RELEVANCE","DISCLOSED"));
        var first=jobService.alertCandidates(search,user.getId(),0,ids.getLast(),java.time.LocalDateTime.now().minusMinutes(1));org.assertj.core.api.Assertions.assertThat(first).hasSize(21);org.assertj.core.api.Assertions.assertThat(first.stream().map(com.jobassistant.entity.Job::getId)).isSorted();
        var next=jobService.alertCandidates(search,user.getId(),first.getLast().getId(),ids.getLast(),java.time.LocalDateTime.now().minusMinutes(1));org.assertj.core.api.Assertions.assertThat(next).hasSize(1);org.assertj.core.api.Assertions.assertThat(next.getFirst().getSalaryDisplay()).isNotNull();
        var reminder=new com.jobassistant.entity.WorkspaceItem();reminder.setUser(user);reminder.setKind(com.jobassistant.entity.WorkspaceItem.Kind.REMINDER);reminder.setTitle("Owned reminder");reminder.setContent("");reminder.setDueDate(java.time.LocalDate.now());reminder=items.saveAndFlush(reminder);
        org.assertj.core.api.Assertions.assertThat(items.dueNotifications(user.getId(),java.time.LocalDate.now(),java.time.LocalDate.now(),org.springframework.data.domain.PageRequest.of(0,10))).hasSize(1);
        db.update("INSERT INTO notification_deliveries(id,user_id,event_key,created_at) VALUES(?,?,?,CURRENT_TIMESTAMP)",java.util.UUID.randomUUID().toString(),user.getId(),"reminder:"+reminder.getId()+":"+reminder.getDueDate());
        org.assertj.core.api.Assertions.assertThat(db.queryForObject("SELECT concat('reminder:',cast(id as varchar),':',cast(due_date as varchar)) FROM workspace_items WHERE id=?",String.class,reminder.getId())).isEqualTo("reminder:"+reminder.getId()+":"+reminder.getDueDate());
        org.assertj.core.api.Assertions.assertThat(items.dueNotifications(user.getId(),java.time.LocalDate.now(),java.time.LocalDate.now(),org.springframework.data.domain.PageRequest.of(0,10))).isEmpty();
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
        registry.add("job-sources.compensation.enabled", () -> "true");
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
