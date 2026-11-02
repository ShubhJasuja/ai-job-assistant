package com.jobassistant.service;

import com.jobassistant.dto.JobCreateRequest;
import com.jobassistant.dto.JobResponse;
import com.jobassistant.dto.JobSearchPage;
import com.jobassistant.dto.JobSearchSuggestion;
import com.jobassistant.entity.Job;
import com.jobassistant.ingestion.ManualJobIngestion;
import com.jobassistant.enums.RemoteStatus;
import com.jobassistant.repository.JobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests job creation, dedup, retrieval, listing, update, deactivation.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
public class JobServiceTests {
    @Test void compensationFiltersApplyBeforePaginationAndNeverIncludeBlankOrUnknownPay(){
        String company="Pay filter fixture";
        for(int i=0;i<4;i++)jobRepository.saveAndFlush(Job.builder().source("test").sourceJobId("pay-"+i).title("Role "+i).company(company).location("India").employmentType(i==0?"INTERNSHIP":"FULL_TIME").salaryDisplay(i<2?"INR 20,000/month":i==2?" ":null).build());
        var disclosed=new JobFeedFilters(null,null,null,null,"RECENT","DISCLOSED");
        var first=service.recentPage(null,company,null,null,null,true,null,0,1,null,disclosed);
        assertEquals(2,first.totalElements());assertTrue(first.hasNext());
        var next=service.recentPage(null,company,null,null,null,true,null,1,1,null,disclosed);
        assertEquals(1,next.items().size());assertFalse(next.hasNext());assertNotEquals(first.items().getFirst().getId(),next.items().getFirst().getId());
        var internships=service.recentPage(null,company,null,null,null,true,null,0,24,null,new JobFeedFilters(null,null,null,null,"RECENT","INTERNSHIP_WITH_PAY"));
        assertEquals(1,internships.totalElements());assertEquals("INTERNSHIP",internships.items().getFirst().getEmploymentType());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.recentPage(null,company,null,null,null,true,null,0,24,null,new JobFeedFilters(null,null,null,null,"RECENT","FAKE")));
    }
    @Test void precisePublicationSortsSameDayAndRollingWindowsExcludeCreationAndUnknownDates(){
        var now=java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);var company="Precise publication fixture";
        Job newest=jobRepository.saveAndFlush(Job.builder().source("test").sourceJobId("precise-new").title("Newest").company(company).location("India").postedDate(now.atOffset(java.time.ZoneOffset.UTC).toLocalDate()).publishedAt(now.minusSeconds(600)).publicationBasis("PUBLISHED").salaryDisplay("₹15,000/month").build());
        Job earlier=jobRepository.saveAndFlush(Job.builder().source("test").sourceJobId("precise-earlier").title("Earlier").company(company).location("India").postedDate(now.atOffset(java.time.ZoneOffset.UTC).toLocalDate()).publishedAt(now.minusSeconds(3600)).publicationBasis("PUBLISHED").build());
        jobRepository.saveAndFlush(Job.builder().source("test").sourceJobId("precise-old").title("Over24").company(company).location("India").postedDate(now.minusSeconds(86401).atOffset(java.time.ZoneOffset.UTC).toLocalDate()).publishedAt(now.minusSeconds(86401)).publicationBasis("PUBLISHED").build());
        jobRepository.saveAndFlush(Job.builder().source("test").sourceJobId("date-only").title("Date only").company(company).location("India").postedDate(java.time.LocalDate.now(java.time.ZoneOffset.UTC)).build());
        jobRepository.saveAndFlush(Job.builder().source("lever").sourceJobId("creation").title("Creation").company(company).location("India").postedDate(java.time.LocalDate.now(java.time.ZoneOffset.UTC)).sourceCreatedAt(now).publicationBasis("CREATED").build());
        jobRepository.saveAndFlush(Job.builder().source("test").sourceJobId("future").title("Future").company(company).location("India").postedDate(java.time.LocalDate.now(java.time.ZoneOffset.UTC)).publishedAt(now.plusSeconds(86400)).publicationBasis("PUBLISHED").build());
        var recent=service.recentPage(null,company,"India",null,null,true,null,0,24,1);
        assertEquals(List.of(newest.getId(),earlier.getId()),recent.items().stream().map(JobResponse::getId).toList());
        assertEquals(now.minusSeconds(600),recent.items().getFirst().getPublishedAt());assertEquals("₹15,000/month",recent.items().getFirst().getSalaryDisplay());
        assertEquals(4,service.recentPage(null,company,null,null,null,true,null,0,24,7).totalElements());
    }

    @Autowired
    private JobRepository jobRepository;

    private JobService service;
    @Test void relevanceOrdersTheWholeMatchingSetBeforePaginationAndKeepsDateSortingSeparate(){
        var older=jobRepository.saveAndFlush(Job.builder().title("Java Accountant").company("Ranking fixture").location("Basti, UP").countryCode("IN").source("manual").sourceJobId("rank-old").description("Accounting work.").postedDate(LocalDate.now().minusDays(20)).build());
        var newer=jobRepository.saveAndFlush(Job.builder().title("Operations Analyst").company("Ranking fixture").location("Hyderabad, Pakistan").countryCode("PK").source("manual").sourceJobId("rank-new").description("Work with Java teams.").postedDate(LocalDate.now()).build());
        var relevant=service.recentPage("Java","Ranking fixture",null,null,null,true,null,0,1,null,new JobFeedFilters(null,null,null,null,"RELEVANCE"));assertEquals(2,relevant.totalElements());assertTrue(relevant.hasNext());assertEquals(older.getId(),relevant.items().getFirst().getId());
        var second=service.recentPage("Java","Ranking fixture",null,null,null,true,null,1,1,null,new JobFeedFilters(null,null,null,null,"RELEVANCE"));assertEquals(newer.getId(),second.items().getFirst().getId());
        assertEquals(newer.getId(),service.recentPage("Java","Ranking fixture",null,null,null,true,null,0,1,null).items().getFirst().getId());
        var india=service.recentPage(null,"Ranking fixture","India",null,null,true,null,0,24,null);assertEquals(1,india.totalElements());assertEquals(older.getId(),india.items().getFirst().getId());
        assertEquals(2,service.recentPage(null,"Ranking fixture",null,null,null,true,null,0,24,null,new JobFeedFilters(null,null,null,null,"RELEVANCE")).totalElements());
    }
    @Test void employmentFiltersRecognizeSuppliedProviderFormatsWithoutInferringMissingValues(){
        for(String type:List.of("FULL_TIME","Full Time Employee","Full-time","FullTime","PART_TIME","Part-time","Intern","INTERNSHIP","International contract")){
            jobRepository.saveAndFlush(Job.builder().title("Analyst").company("Employment fixture").location("India").source("lever").sourceJobId(type).employmentType(type).build());
        }
        jobRepository.saveAndFlush(Job.builder().title("Unknown role").company("Employment fixture").location("India").source("lever").sourceJobId("unknown").build());
        assertEquals(4,service.searchPage(null,null,"India",null,"FULL_TIME",true,null,0,1).totalElements());
        assertEquals(2,service.searchPage(null,null,"India",null,"PART_TIME",true,null,0,24).totalElements());
        assertEquals(2,service.searchPage(null,null,"India",null,"INTERNSHIP",true,null,0,24).totalElements());
    }
    @Test void sourceArrangementAndCapabilityAreFilteredBeforePagination(){
        var one=jobRepository.saveAndFlush(Job.builder().title("Finance Intern").company("Example").location("India").source("ashby").sourceJobId("fixture:1").remoteStatus(RemoteStatus.HYBRID).employmentType("INTERNSHIP").applicationUrl("https://example.test/apply/1").build());
        jobRepository.saveAndFlush(Job.builder().title("Support role").company("Other").location("India").source("greenhouse").sourceJobId("fixture:2").remoteStatus(RemoteStatus.ON_SITE).build());
        var page=service.recentPage(null,null,"India",null,"INTERNSHIP",true,null,0,1,null,new JobFeedFilters("ashby","HYBRID","UNKNOWN","EXTERNAL_APPLY"));
        assertEquals(1,page.totalElements());assertEquals(one.getId(),page.items().getFirst().getId());assertFalse(page.hasNext());
        assertEquals(0,service.recentPage(null,null,null,null,null,true,null,0,24,null,new JobFeedFilters(null,null,null,"DIRECT_APPLY")).totalElements());
    }

    @BeforeEach
    void setUp() {
        jobRepository.deleteAll();
        service = new JobService(jobRepository, new ManualJobIngestion(), new JobSkillNormalizer());
    }

    @Test
    void createAndRetrieveJob() {
        JobCreateRequest req = new JobCreateRequest();
        req.setTitle("Backend Developer");
        req.setCompany("Acme");
        req.setLocation("Remote");
        req.setRemoteStatus(RemoteStatus.REMOTE);
        req.setEmploymentType("FULL_TIME");

        JobResponse created = service.createJob(req);
        assertNotNull(created.getId());
        assertEquals("Backend Developer", created.getTitle());
        assertEquals("Acme", created.getCompany());
        assertTrue(created.getIsActive());
    }

    @Test
    void duplicateJobRejected() {
        JobCreateRequest req = new JobCreateRequest();
        req.setTitle("Dev");
        req.setCompany("Acme");
        req.setSourceJobId("ext-123");

        service.createJob(req);

        JobCreateRequest req2 = new JobCreateRequest();
        req2.setTitle("Dev Duplicate");
        req2.setCompany("Acme");
        req2.setSourceJobId("ext-123");

        var ex = assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.createJob(req2));
        assertEquals(409,ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("Duplicate"));
    }

    @Test void longValidManualJobsHaveStableBoundedDefaultIdentifiers(){
        var request=new JobCreateRequest();request.setTitle("Role "+"x".repeat(507));request.setCompany("c".repeat(255));
        var first=service.createJob(request);jobRepository.flush();
        var saved=jobRepository.findById(first.getId()).orElseThrow();assertTrue(saved.getSourceJobId().length()<=255);assertEquals(request.getTitle(),saved.getTitle());
        var duplicate=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.createJob(request));assertEquals(409,duplicate.getStatusCode().value());
        request.setTitle(request.getTitle().substring(0,511)+"y");
        var second=service.createJob(request);jobRepository.flush();assertNotEquals(first.getId(),second.getId());
        assertNotEquals(saved.getSourceJobId(),jobRepository.findById(second.getId()).orElseThrow().getSourceJobId());
    }

    @Test void missingJobMutationsReturnNotFoundInsteadOfServerErrors(){
        var update=new JobCreateRequest();update.setTitle("Role");update.setCompany("Fixture");
        var missingUpdate=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.updateJob(Long.MAX_VALUE,update));assertEquals(404,missingUpdate.getStatusCode().value());
        var missingDelete=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.deactivateJob(Long.MAX_VALUE));assertEquals(404,missingDelete.getStatusCode().value());
    }

    @Test void shortDefaultIdentifiersRemainCompatibleAndBlankMeansOmitted(){
        var request=new JobCreateRequest();request.setTitle("Backend Developer");request.setCompany("Acme");
        var created=service.createJob(request);assertEquals("backend developer-acme",jobRepository.findById(created.getId()).orElseThrow().getSourceJobId());
        request.setSourceJobId("  ");var duplicate=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.createJob(request));assertEquals(409,duplicate.getStatusCode().value());
    }

    @Test void invalidSuggestionFieldsAreClientErrors(){
        var failure=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.searchSuggestions("java","unsupported"));assertEquals(400,failure.getStatusCode().value());
    }

    @Test
    void listJobsFiltered() {
        JobCreateRequest r1 = new JobCreateRequest();
        r1.setTitle("Java Developer");
        r1.setCompany("Acme");
        r1.setLocation("Bangalore");
        r1.setEmploymentType("FULL_TIME");
        service.createJob(r1);

        JobCreateRequest r2 = new JobCreateRequest();
        r2.setTitle("Python Intern");
        r2.setCompany("Beta");
        r2.setLocation("Remote");
        r2.setEmploymentType("INTERNSHIP");
        service.createJob(r2);

        List<JobResponse> all = service.listJobs(null, null, null, null, null, null);
        assertEquals(2, all.size());

        List<JobResponse> byCompany = service.listJobs(null, "Acme", null, null, null, null);
        assertEquals(1, byCompany.size());
        assertEquals("Java Developer", byCompany.get(0).getTitle());

        List<JobResponse> byKeyword = service.listJobs("python", null, null, null, null, null);
        assertEquals(1, byKeyword.size());
        assertEquals("Python Intern", byKeyword.get(0).getTitle());

        List<JobResponse> byType = service.listJobs(null, null, null, null, "INTERNSHIP", null);
        assertEquals(1, byType.size());
    }

    @Test
    void deactivateJob() {
        JobCreateRequest req = new JobCreateRequest();
        req.setTitle("Dev");
        req.setCompany("Acme");
        JobResponse created = service.createJob(req);

        service.deactivateJob(created.getId());
        JobResponse updated = service.getJobById(created.getId()).orElseThrow();
        assertFalse(updated.getIsActive());
    }

    @Test
    void updateJob() {
        JobCreateRequest req = new JobCreateRequest();
        req.setTitle("Junior Dev");
        req.setCompany("Acme");
        JobResponse created = service.createJob(req);

        JobCreateRequest update = new JobCreateRequest();
        update.setTitle("Senior Dev");
        JobResponse updated = service.updateJob(created.getId(), update);
        assertEquals("Senior Dev", updated.getTitle());
    }

    @Test
    void keywordSearchMatchesTechnologySkillsAndEquivalentSoftwareRoles() {
        JobCreateRequest request = new JobCreateRequest();
        request.setTitle("Software Engineer");
        request.setCompany("Acme");
        request.setLocation("San Francisco");
        request.setSkills(List.of("Java"));
        service.createJob(request);

        List<JobResponse> technologyMatches =
                service.listJobs("java", null, null, null, null, true);
        List<JobResponse> roleMatches =
                service.listJobs("software developer", null, null, null, null, true);

        assertEquals(1, technologyMatches.size());
        assertEquals(1, roleMatches.size());
        assertEquals("Software Engineer", roleMatches.get(0).getTitle());
    }

    @Test
    void singleCharacterSearchUsesWordPrefixesInsteadOfMatchingEveryDescription() {
        JobCreateRequest javaJob = new JobCreateRequest();
        javaJob.setTitle("Platform Engineer");
        javaJob.setCompany("Acme");
        javaJob.setDescription("Build services for our growing platform.");
        javaJob.setSkills(List.of("Java"));
        service.createJob(javaJob);

        JobCreateRequest unrelatedJob = new JobCreateRequest();
        unrelatedJob.setTitle("Backend Engineer");
        unrelatedJob.setCompany("Beta");
        unrelatedJob.setDescription("Join an experienced team and build reliable services.");
        service.createJob(unrelatedJob);

        List<JobResponse> matches = service.listJobs("j", null, null, null, null, true);

        assertEquals(1, matches.size());
        assertEquals("Platform Engineer", matches.get(0).getTitle());
    }

    @Test
    void suggestionsIncludeTechnologyRoleAliasesAndPrefixMatchedLocations() {
        JobCreateRequest request = new JobCreateRequest();
        request.setTitle("Software Engineer");
        request.setCompany("Acme");
        request.setLocation("San Francisco");
        request.setSkills(List.of("Java"));
        service.createJob(request);

        List<JobSearchSuggestion> keywordSuggestions =
                service.searchSuggestions("j", "keyword");
        List<JobSearchSuggestion> roleSuggestions =
                service.searchSuggestions("sof", "keyword");
        List<JobSearchSuggestion> locationSuggestions =
                service.searchSuggestions("s", "location");
        List<JobSearchSuggestion> inLocationWordSuggestions =
                service.searchSuggestions("fra", "location");
        List<JobSearchSuggestion> companySuggestions =
                service.searchSuggestions("ac", "company");
        List<JobSearchSuggestion> skillSuggestions =
                service.searchSuggestions("jav", "skill");

        assertTrue(keywordSuggestions.stream().anyMatch(suggestion ->
                suggestion.value().equals("Java") && suggestion.category().equals("TECHNOLOGY")));
        assertTrue(roleSuggestions.stream().anyMatch(suggestion ->
                suggestion.value().equals("Software Developer") && suggestion.category().equals("ROLE")));
        assertTrue(locationSuggestions.stream().anyMatch(suggestion ->
                suggestion.value().equals("San Francisco")));
        assertTrue(inLocationWordSuggestions.stream().anyMatch(suggestion ->
                suggestion.value().equals("San Francisco")));
        assertTrue(companySuggestions.stream().anyMatch(suggestion ->
                suggestion.value().equals("Acme") && suggestion.category().equals("COMPANY")));
        assertTrue(skillSuggestions.stream().anyMatch(suggestion ->
                suggestion.value().equals("Java") && suggestion.category().equals("TECHNOLOGY")));
    }

    @Test
    void searchPageReturnsBoundedResultsAndPagingMetadata() {
        for (String title : List.of("Backend Engineer", "Frontend Engineer", "Platform Engineer")) {
            JobCreateRequest request = new JobCreateRequest();
            request.setTitle(title);
            request.setCompany("Acme");
            service.createJob(request);
        }

        JobSearchPage<JobResponse> firstPage =
                service.searchPage(null, null, null, null, null, true, null, 0, 2);
        JobSearchPage<JobResponse> lastPage =
                service.searchPage(null, null, null, null, null, true, null, 2, 2);

        assertEquals(3, firstPage.totalElements());
        assertEquals(2, firstPage.items().size());
        assertTrue(firstPage.hasNext());
        assertEquals(3, lastPage.totalElements());
        assertEquals(1, lastPage.items().size());
        assertFalse(lastPage.hasNext());

        JobSearchPage<JobResponse> unalignedPage =
                service.searchPage(null, null, null, null, null, true, null, 1, 1);
        assertEquals(3, unalignedPage.totalElements());
        assertEquals(firstPage.items().get(1).getId(), unalignedPage.items().get(0).getId());
        assertTrue(unalignedPage.hasNext());
    }

    @Test
    void searchPageKeepsKeywordAndPartialSkillFiltersInTheDatabaseQuery() {
        JobCreateRequest matchingJob = new JobCreateRequest();
        matchingJob.setTitle("Platform Engineer");
        matchingJob.setCompany("Acme");
        matchingJob.setSkills(List.of("Java"));
        service.createJob(matchingJob);

        JobCreateRequest unrelatedJob = new JobCreateRequest();
        unrelatedJob.setTitle("Backend Engineer");
        unrelatedJob.setCompany("Beta");
        unrelatedJob.setSkills(List.of("Python"));
        service.createJob(unrelatedJob);

        JobSearchPage<JobResponse> byKeyword =
                service.searchPage("java", null, null, null, null, true, null, 0, 1);
        JobSearchPage<JobResponse> bySkill =
                service.searchPage(null, null, null, null, null, true, "jav", 0, 1);

        assertEquals(1, byKeyword.totalElements());
        assertEquals("Platform Engineer", byKeyword.items().get(0).getTitle());
        assertEquals(1, bySkill.totalElements());
        assertEquals("Platform Engineer", bySkill.items().get(0).getTitle());
        assertFalse(byKeyword.hasNext());
    }

    @Test
    void searchPageRejectsInvalidPageBounds() {
        var negative=assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.searchPage(null, null, null, null, null, true, null, -1, 10));
        var oversized=assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.searchPage(null, null, null, null, null, true, null, 0, 101));
        assertEquals(400,negative.getStatusCode().value());assertEquals(400,oversized.getStatusCode().value());
    }

    @Test
    void reconciliationDeactivatesOnlyMissingListingsAndKeepsTheirRecords() {
        LocalDateTime refreshStartedAt = LocalDateTime.now().minusHours(1);
        Job stale = jobRepository.saveAndFlush(Job.builder()
                .title("Old listing")
                .company("Greenhouse Co")
                .location("Remote")
                .source("greenhouse")
                .sourceJobId("board:old")
                .lastSeenAt(refreshStartedAt.minusDays(2))
                .isActive(true)
                .build());
        Job seenInRefresh = jobRepository.saveAndFlush(Job.builder()
                .title("Current listing")
                .company("Greenhouse Co")
                .location("Remote")
                .source("greenhouse")
                .sourceJobId("board:current")
                .lastSeenAt(refreshStartedAt.plusMinutes(1))
                .isActive(true)
                .build());

        int deactivated = jobRepository.deactivateNotSeenSince("greenhouse", refreshStartedAt);

        assertEquals(1, deactivated);
        assertFalse(jobRepository.findById(stale.getId()).orElseThrow().getIsActive());
        assertTrue(jobRepository.findById(seenInRefresh.getId()).orElseThrow().getIsActive());
        assertEquals("Old listing", jobRepository.findById(stale.getId()).orElseThrow().getTitle());
    }

    @Test
    void recentJobsAreOrderedAndUnknownDatesExcludedFromWindow() {
        Job old = Job.builder().title("Old").source("test").sourceJobId("old").company("Acme").location("Remote").isActive(true).postedDate(LocalDate.now().minusDays(60)).build();
        Job fresh = Job.builder().title("Fresh").source("test").sourceJobId("fresh").company("Acme").location("Remote").isActive(true).postedDate(LocalDate.now()).build();
        Job unknown = Job.builder().title("Unknown").source("test").sourceJobId("unknown").company("Acme").location("Remote").isActive(true).build();
        jobRepository.saveAllAndFlush(List.of(old, fresh, unknown));
        var first = service.recentPage(null,null,null,null,null,true,null,0,1,null);
        assertEquals("Fresh", first.items().get(0).getTitle());
        assertEquals(3, first.totalElements());
        assertTrue(first.hasNext());
        var last = service.recentPage(null,null,null,null,null,true,null,2,1,null);
        assertEquals("Unknown", last.items().get(0).getTitle());
        assertFalse(last.hasNext());
        var recent = service.recentPage(null,null,null,null,null,true,null,0,24,7);
        assertEquals(1, recent.totalElements());
        assertEquals("Fresh", recent.items().get(0).getTitle());
    }

    @Test void indiaFilterIncludesCityOnlyListings() {
        JobCreateRequest request=new JobCreateRequest();request.setTitle("Engineer");request.setCompany("Acme");request.setLocation("Bengaluru");service.createJob(request);
        assertEquals(1,service.recentPage(null,null,"India",null,null,true,null,0,24,null).totalElements());
        assertEquals(1,service.recentPage(null,null,"Bangalore",null,null,true,null,0,24,null).totalElements());
    }
}
