package com.jobassistant.service;

import com.jobassistant.dto.JobCreateRequest;
import com.jobassistant.dto.JobResponse;
import com.jobassistant.dto.JobSearchPage;
import com.jobassistant.dto.JobSearchSuggestion;
import com.jobassistant.dto.JobSuggestionCandidate;
import com.jobassistant.entity.Job;
import com.jobassistant.entity.JobSkill;
import com.jobassistant.ingestion.ManualJobIngestion;
import com.jobassistant.repository.JobRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Service for job ingestion and management.
 * Jobs are shared/global data — not owned by a single user.
 * Duplicate detection: same (source, sourceJobId) is rejected.
 *
 * Search predicates and pagination are evaluated by the database.
 */
@Service
public class JobService {
    private ApplicationIdentityService applicationIdentity;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    public void configureApplicationIdentity(ApplicationIdentityService applicationIdentity){this.applicationIdentity=applicationIdentity;}
    private com.jobassistant.repository.CandidateProfileRepository rankingProfiles;
    @org.springframework.beans.factory.annotation.Autowired public void configureRankingProfiles(com.jobassistant.repository.CandidateProfileRepository profiles){this.rankingProfiles=profiles;}

    private final JobRepository jobRepository;
    private com.jobassistant.service.assistance.ApplicationAdapterRegistry adapters;
    @org.springframework.beans.factory.annotation.Autowired
    public void configureAdapters(com.jobassistant.service.assistance.ApplicationAdapterRegistry adapters){this.adapters=adapters;}
    private JobResponse responseFor(Job job){var dto=JobResponse.from(job);if(adapters!=null)dto.setApplicationCapability(adapters.capability(job).method());return dto;}

    private final ManualJobIngestion manualIngestion;
    private final JobSkillNormalizer skillNormalizer;

    public JobService(JobRepository jobRepository, ManualJobIngestion manualIngestion,
                      JobSkillNormalizer skillNormalizer) {
        this.jobRepository = jobRepository;
        this.manualIngestion = manualIngestion;
        this.skillNormalizer = skillNormalizer;
    }

    @Transactional
    public JobResponse createJob(JobCreateRequest request) {
        Optional<Job> normalized = manualIngestion.ingest(
                request.getTitle(), request.getCompany(), request.getLocation(),
                request.getRemoteStatus(), request.getEmploymentType(),
                request.getDescription(), request.getApplicationUrl(),
                request.getSourceJobId(), request.getPostedDate(), request.getDeadline());
        if (normalized.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid job data");
        }
        Job job = normalized.get();
        JobText.normalizeMetadata(job);
        skillNormalizer.apply(job, request.getSkills(), job.getTitle(), job.getDescription());
        // Duplicate detection: same (source, sourceJobId) must not exist
        if (jobRepository.findBySourceAndSourceJobId(job.getSource(), job.getSourceJobId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Duplicate job: same source and sourceJobId already exists");
        }
        Job saved = jobRepository.save(job);
        return JobResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Optional<JobResponse> getJobById(Long id) {
        return jobRepository.findById(id).map(this::responseFor);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> listJobs(String keyword, String company, String location,
                                      Boolean remote, String employmentType, Boolean active) {
        return listJobs(keyword, company, location, remote, employmentType, active, null);
    }

    @Transactional(readOnly = true)
    public List<JobResponse> listJobs(String keyword, String company, String location,
                                      Boolean remote, String employmentType, Boolean active, String skill) {
        List<Job> results = searchJobs(keyword, company, location, remote, employmentType, active, skill);
        return results.stream()
                .map(this::responseFor)
                .toList();
    }

    @Transactional(readOnly = true)
    public JobSearchPage<JobResponse> searchPage(
            String keyword, String company, String location, Boolean remote,
            String employmentType, Boolean active, String skill, int offset, int limit) {
        validatePageWindow(offset, limit);
        Page<Job> results = pageEntities(keyword, company, location, remote, employmentType, active, skill, offset, limit, null, null, "ALL");
        List<JobResponse> items = results.getContent().stream()
                .map(this::responseFor)
                .toList();
        return new JobSearchPage<>(items, results.getTotalElements(),
                (long) offset + items.size() < results.getTotalElements());
    }

    @Transactional(readOnly=true)
    public JobSearchPage<JobResponse> recentPage(String keyword,String company,String location,Boolean remote,
            String employmentType,Boolean active,String skill,int offset,int limit,Integer days) {
        return recentPage(keyword,company,location,remote,employmentType,active,skill,offset,limit,days,JobFeedFilters.EMPTY);
    }
    @Transactional(readOnly=true)
    public JobSearchPage<JobResponse> recentPage(String keyword,String company,String location,Boolean remote,
            String employmentType,Boolean active,String skill,int offset,int limit,Integer days,JobFeedFilters filters) {
        Page<Job> page=pageEntities(keyword,company,location,remote,employmentType,active,skill,offset,limit,days,null,"ALL",filters);
        return new JobSearchPage<>(page.map(this::responseFor).getContent(),page.getTotalElements(),offset+(long)page.getNumberOfElements()<page.getTotalElements());
    }

    public Page<Job> pageEntities(String keyword,String company,String location,Boolean remote,String employmentType,
            Boolean active,String skill,int offset,int limit,Integer days,Long userId,String state) {
        return pageEntities(keyword,company,location,remote,employmentType,active,skill,offset,limit,days,userId,state,JobFeedFilters.EMPTY);
    }
    public Page<Job> pageEntities(String keyword,String company,String location,Boolean remote,String employmentType,
            Boolean active,String skill,int offset,int limit,Integer days,Long userId,String state,JobFeedFilters filters) {
        validatePageWindow(offset,limit);
        boolean rank=filters.relevance();
        var profile=rank&&userId!=null&&rankingProfiles!=null?rankingProfiles.findByUserId(userId).orElse(null):null;
        var rankSkills=new java.util.LinkedHashSet<String>();
        if(rank&&userId!=null&&applicationIdentity!=null)applicationIdentity.matchingSkills(userId).stream().map(MatchingEngine::canonicalSkill).forEach(rankSkills::add);
        if(profile!=null)profile.getSkills().stream().map(com.jobassistant.entity.Skill::getName).filter(java.util.Objects::nonNull).map(MatchingEngine::canonicalSkill).forEach(rankSkills::add);
        List<String> profileSkills=rankSkills.stream().limit(100).toList();
        List<String> roleTerms=profile==null||profile.getPreferredRoles()==null?List.of():java.util.Arrays.stream(profile.getPreferredRoles().split("[,;]")).map(String::trim).filter(t->!t.isBlank()).limit(3).toList();
        if(days!=null && (days<1 || days>365)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Posted window must be 1–365 days");
        final java.time.Instant publicationNow=java.time.Instant.now();
        Specification<Job> extra=(root,query,builder) -> {
            var knownDate=builder.and(root.get("publicationBasis").in("DATE","PUBLISHED"),builder.isNotNull(root.get("postedDate")),builder.lessThanOrEqualTo(root.get("postedDate"),java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(1)));
            var knownInstant=builder.and(builder.isNotNull(root.get("publishedAt")),builder.lessThanOrEqualTo(root.get("publishedAt"),publicationNow));
            var knownPublication=builder.or(builder.and(builder.isNull(root.get("publishedAt")),knownDate),knownInstant);
            if(query.getResultType()!=Long.class && query.getResultType()!=long.class) {
                var orders=new ArrayList<jakarta.persistence.criteria.Order>();
                if(rank&&((keyword!=null&&!keyword.isBlank())||!profileSkills.isEmpty()||!roleTerms.isEmpty())){jakarta.persistence.criteria.Expression<Integer> relevance=builder.literal(0);
                    if(keyword!=null&&!keyword.isBlank()){relevance=builder.sum(relevance,builder.<Integer>selectCase().when(contains(builder,root.get("title"),keyword.toLowerCase(Locale.ROOT)),30).otherwise(0));relevance=builder.sum(relevance,builder.<Integer>selectCase().when(contains(builder,root.get("company"),keyword.toLowerCase(Locale.ROOT)),10).otherwise(0));}
                    if(!profileSkills.isEmpty()){
                        var count=query.subquery(Long.class);var evidence=count.from(JobSkill.class);var name=builder.lower(evidence.<String>get("skill_name"));
                        var normalized=builder.<String>selectCase().when(name.in("react.js","reactjs"),"react").when(name.in("nodejs","node js"),"node.js").when(builder.equal(name,"postgres"),"postgresql").otherwise(name);
                        count.select(builder.countDistinct(normalized)).where(builder.equal(evidence.get("job").get("id"),root.get("id")),normalized.in(profileSkills));
                        relevance=builder.sum(relevance,builder.prod(builder.toInteger(count),8));
                    }
                    for(String term:roleTerms)relevance=builder.sum(relevance,builder.<Integer>selectCase().when(contains(builder,root.get("title"),term.toLowerCase(Locale.ROOT)),20).otherwise(0));
                    orders.add(builder.desc(relevance));
                }
                orders.add(builder.asc(builder.selectCase().when(knownPublication,0).otherwise(1)));
                orders.add(builder.desc(builder.<java.time.LocalDate>selectCase().when(knownPublication,root.get("postedDate")).otherwise(builder.nullLiteral(java.time.LocalDate.class))));
                orders.add(builder.asc(builder.selectCase().when(knownInstant,0).otherwise(1)));
                orders.add(builder.desc(builder.<java.time.Instant>selectCase().when(knownInstant,root.get("publishedAt")).otherwise(builder.nullLiteral(java.time.Instant.class))));
                orders.add(builder.desc(root.get("id")));query.orderBy(orders);
            }
            List<Predicate> predicates=new ArrayList<>();
            if(days!=null) {
                var precise=builder.and(knownInstant,builder.greaterThanOrEqualTo(root.get("publishedAt"),publicationNow.minus(java.time.Duration.ofDays(days))));
                // A date-only posting cannot prove that it falls within a rolling 24-hour window.
                predicates.add(days==1?precise:builder.or(precise,builder.and(builder.isNull(root.get("publishedAt")),knownDate,builder.greaterThanOrEqualTo(root.get("postedDate"),java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(days)))));
            }
            if(userId!=null) {
                var applications=query.subquery(Long.class);
                var app=applications.from(com.jobassistant.entity.Application.class);
                applications.select(app.get("id")).where(builder.equal(app.get("job"),root),builder.equal(app.get("user").get("id"),userId));
                var preference=query.subquery(Long.class);
                var pref=preference.from(com.jobassistant.entity.JobUserState.class);
                String filter=state==null?"ALL":state.trim().toUpperCase(Locale.ROOT);
                if(!List.of("ALL","SAVED","INTERESTED","NOT_INTERESTED","APPLIED","TRACKED").contains(filter))
                    throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Unknown discovery state");
                if(filter.equals("APPLIED") || filter.equals("TRACKED")) {
                    var submitted=app.get("status").in(com.jobassistant.enums.ApplicationStatus.APPLIED,com.jobassistant.enums.ApplicationStatus.OA,
                        com.jobassistant.enums.ApplicationStatus.INTERVIEW,com.jobassistant.enums.ApplicationStatus.OFFER,com.jobassistant.enums.ApplicationStatus.REJECTED);
                    applications.where(builder.equal(app.get("job"),root),builder.equal(app.get("user").get("id"),userId),filter.equals("APPLIED")?submitted:builder.not(submitted));
                    predicates.add(builder.exists(applications));
                } else {
                    var target=filter.equals("SAVED")||filter.equals("INTERESTED")?com.jobassistant.enums.JobUserStateType.INTERESTED:com.jobassistant.enums.JobUserStateType.NOT_INTERESTED;
                    preference.select(pref.get("id")).where(builder.equal(pref.get("job"),root),builder.equal(pref.get("user").get("id"),userId),builder.equal(pref.get("state"),target));
                    predicates.add(filter.equals("ALL")?builder.or(builder.exists(applications),builder.not(builder.exists(preference))):builder.and(builder.not(builder.exists(applications)),builder.exists(preference)));
                }
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return jobRepository.findAll(searchSpecification(keyword,company,location,remote,employmentType,active,skill).and(extra).and(filters.specification(adapters)),new OffsetPageable(offset,limit,Sort.unsorted()));
    }

    /** Bounded ID cursor: new matching inventory, never a full-catalog in-memory scan. */
    @Transactional(readOnly=true)
    public List<Job> alertCandidates(SavedJobSearch search,Long owner,long after,long through,java.time.LocalDateTime since){
        search.feed().relevance();
        Specification<Job> eligibility=(root,query,b)->{
            var p=new ArrayList<Predicate>();var now=java.time.Instant.now();
            p.add(b.greaterThan(root.get("id"),after));p.add(b.lessThanOrEqualTo(root.get("id"),through));
            p.add(b.greaterThanOrEqualTo(root.get("ingestedAt"),since));
            if(search.postedWithinDays()!=null){
                int days=search.postedWithinDays();
                var precise=b.and(b.equal(root.get("publicationBasis"),"PUBLISHED"),b.lessThanOrEqualTo(root.get("publishedAt"),now),b.greaterThanOrEqualTo(root.get("publishedAt"),now.minus(java.time.Duration.ofDays(days))));
                var dated=b.and(b.isNull(root.get("publishedAt")),root.get("publicationBasis").in("DATE","PUBLISHED"),b.greaterThanOrEqualTo(root.get("postedDate"),java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(days)),b.lessThanOrEqualTo(root.get("postedDate"),java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(1)));
                p.add(days==1?precise:b.or(precise,dated));
            }
            var ignored=query.subquery(Long.class);var state=ignored.from(com.jobassistant.entity.JobUserState.class);
            ignored.select(state.get("id")).where(b.equal(state.get("user").get("id"),owner),b.equal(state.get("job"),root),b.equal(state.get("state"),com.jobassistant.enums.JobUserStateType.NOT_INTERESTED));p.add(b.not(b.exists(ignored)));
            return b.and(p.toArray(Predicate[]::new));
        };
        return jobRepository.findAll(searchSpecification(search.keyword(),search.company(),search.location(),search.remote(),search.employmentType(),true,search.skill()).and(eligibility).and(search.feed().specification(adapters)),org.springframework.data.domain.PageRequest.of(0,21,Sort.by("id"))).getContent();
    }

    private void validatePageWindow(int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Offset must be non-negative and limit must be between 1 and 100");
        }
    }

    @Transactional(readOnly = true)
    public List<Job> searchJobs(String keyword, String company, String location,
                                Boolean remote, String employmentType, Boolean active, String skill) {
        return jobRepository.findAll(
                searchSpecification(keyword, company, location, remote, employmentType, active, skill),
                Sort.by(Sort.Direction.ASC, "id"));
    }

    private Specification<Job> searchSpecification(
            String keyword, String company, String location, Boolean remote,
            String employmentType, Boolean active, String skill) {
        String normalizedKeyword = normalizeFilter(keyword);
        String normalizedCompany = normalizeFilter(company);
        String normalizedLocation = normalizeFilter(location);
        String normalizedEmploymentType = normalizeFilter(employmentType);
        String normalizedSkill = normalizeFilter(skill);
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (active != null) predicates.add(builder.equal(root.get("isActive"), active));
            if (normalizedCompany != null) {
                predicates.add(contains(builder, root.get("company"), normalizedCompany));
            }
            if (normalizedLocation != null) {
                Predicate textLocation=builder.or(JobLocations.terms(normalizedLocation).stream().map(term -> normalizedLocation.equals("india") ? locationWord(builder, root.get("location"), term) : contains(builder, root.get("location"), term)).toArray(Predicate[]::new));
                predicates.add(normalizedLocation.equals("india")?builder.or(builder.equal(root.get("countryCode"),"IN"),builder.and(builder.isNull(root.get("countryCode")),textLocation)):textLocation);
            }
            if (normalizedEmploymentType != null) {
                List<String> aliases=switch(normalizedEmploymentType){
                    case "full_time" -> List.of("full_time","full time","full-time","fulltime");
                    case "part_time" -> List.of("part_time","part time","part-time","parttime");
                    default -> List.of(normalizedEmploymentType);
                };
                Predicate employment=builder.or(aliases.stream().map(alias->contains(builder,root.get("employmentType"),alias)).toArray(Predicate[]::new));
                if("internship".equals(normalizedEmploymentType))employment=builder.or(employment,builder.equal(builder.lower(root.get("employmentType")),"intern"));
                predicates.add(employment);
            }
            if (remote != null) {
                List<com.jobassistant.enums.RemoteStatus> statuses = remote
                        ? List.of(com.jobassistant.enums.RemoteStatus.REMOTE,
                                  com.jobassistant.enums.RemoteStatus.HYBRID)
                        : List.of(com.jobassistant.enums.RemoteStatus.ON_SITE);
                predicates.add(root.get("remoteStatus").in(statuses));
            }
            if (normalizedSkill != null) {
                predicates.add(skillExists(root, query, builder,
                        skillRoot -> contains(builder, skillRoot.get("skill_name"), normalizedSkill)));
            }
            if (normalizedKeyword != null) {
                predicates.add(keywordPredicate(root, query, builder, normalizedKeyword));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Predicate locationWord(jakarta.persistence.criteria.CriteriaBuilder builder, jakarta.persistence.criteria.Expression<String> field, String word) {
        jakarta.persistence.criteria.Expression<String> value=builder.lower(field);
        for(String punctuation:List.of(",","/","-","(",")")) value=builder.function("replace",String.class,value,builder.literal(punctuation),builder.literal(" "));
        return builder.like(builder.concat(builder.concat(" ",value)," "),"% "+word+" %");
    }

    private Predicate keywordPredicate(
            Root<Job> root, jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder builder, String keyword) {
        if (keyword.length() == 1) {
            List<Predicate> prefixes = new ArrayList<>();
            for (String field : List.of("title", "company", "location")) {
                prefixes.add(startsWithWord(builder, root.get(field), keyword));
            }
            prefixes.add(skillExists(root, query, builder,
                    skillRoot -> startsWithWord(builder, skillRoot.get("skill_name"), keyword)));
            return builder.or(prefixes.toArray(Predicate[]::new));
        }

        List<Predicate> terms = new ArrayList<>();
        for (String term : keyword.split("\\s+")) {
            if (term.isBlank()) continue;
            List<Predicate> matches = searchableFields(root, query, builder, term);
            if (isDeveloperEngineerSynonym(term)) {
                for (String synonym : List.of("developer", "engineer", "development")) {
                    matches.addAll(searchableFields(root, query, builder, synonym));
                }
            }
            terms.add(builder.or(matches.toArray(Predicate[]::new)));
        }
        return terms.isEmpty() ? builder.conjunction() : builder.and(terms.toArray(Predicate[]::new));
    }

    private List<Predicate> searchableFields(
            Root<Job> root, jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder builder, String term) {
        List<Predicate> matches = new ArrayList<>();
        for (String field : List.of("title", "company", "location", "description")) {
            matches.add(contains(builder, root.get(field), term));
        }
        matches.add(skillExists(root, query, builder,
                skillRoot -> contains(builder, skillRoot.get("skill_name"), term)));
        return matches;
    }

    private Predicate skillExists(
            Root<Job> root, jakarta.persistence.criteria.CriteriaQuery<?> query,
            jakarta.persistence.criteria.CriteriaBuilder builder,
            java.util.function.Function<Root<JobSkill>, Predicate> matcher) {
        Subquery<Integer> subquery = query.subquery(Integer.class);
        Root<JobSkill> skillRoot = subquery.from(JobSkill.class);
        subquery.select(builder.literal(1))
                .where(builder.equal(skillRoot.get("job"), root), matcher.apply(skillRoot));
        return builder.exists(subquery);
    }

    private Predicate contains(jakarta.persistence.criteria.CriteriaBuilder builder,
                               jakarta.persistence.criteria.Path<String> field, String value) {
        return builder.like(builder.lower(field), "%" + escapeLike(value) + "%", '\\');
    }

    private Predicate startsWithWord(jakarta.persistence.criteria.CriteriaBuilder builder,
                                     jakarta.persistence.criteria.Path<String> field, String value) {
        String escaped = escapeLike(value);
        var normalizedField = builder.lower(field);
        List<Predicate> patterns = new ArrayList<>();
        patterns.add(builder.like(normalizedField, escaped + "%", '\\'));
        for (char separator : " \t\n\r-_/.,:;()[]{}+&#".toCharArray()) {
            patterns.add(builder.like(normalizedField,
                    "%" + escapeLike(String.valueOf(separator)) + escaped + "%", '\\'));
        }
        return builder.or(patterns.toArray(Predicate[]::new));
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Transactional(readOnly = true)
    public List<JobSearchSuggestion> searchSuggestions(String query, String field) {
        String prefix = normalizeFilter(query);
        if (prefix == null) return List.of();

        String normalizedField = field == null ? "keyword" : field.trim().toLowerCase(Locale.ROOT);
        if (!List.of("keyword", "location", "company", "skill").contains(normalizedField)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Suggestion field must be keyword, company, skill, or location");
        }

        Map<String, SuggestionCount> suggestions = new LinkedHashMap<>();
        String escapedPrefix = escapeLike(prefix);
        String prefixPattern = escapedPrefix + "%";
        String wordPattern = "% " + escapedPrefix + "%";
        Pageable suggestionLimit = PageRequest.of(0, 25);
        if (normalizedField.equals("location")) {
            addCandidates(suggestions, jobRepository.findLocationSuggestions(
                    prefixPattern, wordPattern, suggestionLimit), "LOCATION", prefix, false);
        } else if (normalizedField.equals("company")) {
            addCandidates(suggestions, jobRepository.findCompanySuggestions(
                    prefixPattern, wordPattern, suggestionLimit), "COMPANY", prefix, false);
        } else if (normalizedField.equals("skill")) {
            addCandidates(suggestions, jobRepository.findSkillSuggestions(
                    prefixPattern, wordPattern, suggestionLimit), "TECHNOLOGY", prefix, false);
        } else {
            List<JobSuggestionCandidate> titles = jobRepository.findTitleSuggestions(
                    prefixPattern, wordPattern, suggestionLimit);
            addCandidates(suggestions, titles, "ROLE", prefix, true);
            addCandidates(suggestions, jobRepository.findCompanySuggestions(
                    prefixPattern, wordPattern, suggestionLimit), "COMPANY", prefix, false);
            addCandidates(suggestions, jobRepository.findSkillSuggestions(
                    prefixPattern, wordPattern, suggestionLimit), "TECHNOLOGY", prefix, false);
        }

        return suggestions.values().stream()
                .sorted(java.util.Comparator.comparingLong(SuggestionCount::matches).reversed()
                        .thenComparing(SuggestionCount::value, String.CASE_INSENSITIVE_ORDER))
                .limit(8)
                .map(suggestion -> new JobSearchSuggestion(
                        suggestion.value(), suggestion.category(), suggestion.matches()))
                .toList();
    }

    private boolean isDeveloperEngineerSynonym(String term) {
        return term.equals("developer") || term.equals("developers") || term.equals("engineer")
                || term.equals("engineers") || term.equals("development") || term.equals("dev");
    }

    private void addCandidates(Map<String, SuggestionCount> suggestions,
                               List<JobSuggestionCandidate> candidates, String category,
                               String prefix, boolean addRoleAliases) {
        for (JobSuggestionCandidate candidate : candidates) {
            String value = candidate.value();
            if (!startsWithWord(value, prefix)) continue;
            addSuggestion(suggestions, value, category, candidate.matches());
            if (addRoleAliases) addSoftwareRoleAlias(suggestions, value, prefix, candidate.matches());
        }
    }

    private void addSuggestion(Map<String, SuggestionCount> suggestions,
                               String value, String category, long matches) {
        if (value == null || value.isBlank()) return;
        String key = category + ":" + value.toLowerCase(Locale.ROOT);
        SuggestionCount existing = suggestions.get(key);
        if (existing == null) suggestions.put(key, new SuggestionCount(value.trim(), category, matches));
        else existing.increment(matches);
    }

    private void addSoftwareRoleAlias(Map<String, SuggestionCount> suggestions,
                                      String title, String prefix, long matches) {
        if (title == null) return;
        String normalizedTitle = title.toLowerCase(Locale.ROOT);
        if (!normalizedTitle.contains("software")) return;
        if (normalizedTitle.contains("engineer")) {
            addAliasSuggestion(suggestions, "Software Developer", prefix, matches);
        } else if (normalizedTitle.contains("developer") || normalizedTitle.contains("development")) {
            addAliasSuggestion(suggestions, "Software Engineer", prefix, matches);
        }
    }

    private void addAliasSuggestion(Map<String, SuggestionCount> suggestions,
                                    String value, String prefix, long matches) {
        if (!startsWithWord(value, prefix)) return;
        String key = "ROLE:" + value.toLowerCase(Locale.ROOT);
        SuggestionCount existing = suggestions.get(key);
        if (existing == null) suggestions.put(key, new SuggestionCount(value, "ROLE", matches));
        else existing.increment(matches);
    }

    private boolean startsWithWord(String value, String prefix) {
        if (value == null) return false;
        String normalizedValue = value.toLowerCase(Locale.ROOT);
        if (normalizedValue.startsWith(prefix)) return true;
        return java.util.regex.Pattern.compile("[^\\p{Alnum}]+")
                .splitAsStream(normalizedValue)
                .anyMatch(word -> word.startsWith(prefix));
    }

    private static final class SuggestionCount {
        private final String value;
        private final String category;
        private long matches;

        private SuggestionCount(String value, String category, long matches) {
            this.value = value;
            this.category = category;
            this.matches = matches;
        }

        String value() { return value; }
        String category() { return category; }
        long matches() { return matches; }
        void increment(long count) { matches += count; }
    }

    private static final class OffsetPageable implements Pageable {
        private final int offset;
        private final int pageSize;
        private final Sort sort;

        private OffsetPageable(int offset, int pageSize, Sort sort) {
            this.offset = offset;
            this.pageSize = pageSize;
            this.sort = sort;
        }

        @Override
        public int getPageNumber() {
            return offset / pageSize;
        }

        @Override
        public int getPageSize() {
            return pageSize;
        }

        @Override
        public long getOffset() {
            return offset;
        }

        @Override
        public Sort getSort() {
            return sort;
        }

        @Override
        public Pageable next() {
            return new OffsetPageable(offset + pageSize, pageSize, sort);
        }

        @Override
        public Pageable previousOrFirst() {
            return hasPrevious() ? new OffsetPageable(Math.max(0, offset - pageSize), pageSize, sort) : first();
        }

        @Override
        public Pageable first() {
            return new OffsetPageable(0, pageSize, sort);
        }

        @Override
        public Pageable withPage(int pageNumber) {
            if (pageNumber < 0) throw new IllegalArgumentException("Page index must not be less than zero");
            return new OffsetPageable(Math.multiplyExact(pageNumber, pageSize), pageSize, sort);
        }

        @Override
        public boolean hasPrevious() {
            return offset > 0;
        }
    }

    private String normalizeFilter(String value) {
        return value == null || value.isBlank() ? null : value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    @Transactional
    public JobResponse updateJob(Long id, JobCreateRequest request) {
        Job existing = jobRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Job not found"));
        if (request.getTitle() != null && !request.getTitle().isBlank()) existing.setTitle(request.getTitle().trim());
        if (request.getCompany() != null && !request.getCompany().isBlank()) existing.setCompany(request.getCompany().trim());
        if (request.getLocation() != null) {
            existing.setLocation(request.getLocation().trim());
            existing.setCountryCode(JobLocations.countryOf(null, existing.getLocation()));
        }
        if (request.getTitle() != null && !request.getTitle().isBlank()) existing.setExperienceLevel(JobText.experienceLevel(existing.getTitle()));
        if (request.getRemoteStatus() != null) existing.setRemoteStatus(request.getRemoteStatus());
        if (request.getEmploymentType() != null) existing.setEmploymentType(request.getEmploymentType());
        if (request.getDescription() != null) existing.setDescription(request.getDescription());
        if (request.getApplicationUrl() != null) existing.setApplicationUrl(request.getApplicationUrl());
        if (request.getDeadline() != null) existing.setDeadline(request.getDeadline());
        if (request.getSkills() != null) {
            skillNormalizer.apply(existing, request.getSkills(), existing.getTitle(), existing.getDescription());
        }
        Job saved = jobRepository.save(existing);
        return JobResponse.from(saved);
    }

    @Transactional
    public void deactivateJob(Long id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,"Job not found"));
        job.setIsActive(false);
        jobRepository.save(job);
    }

    @Transactional(readOnly = true)
    public boolean isDuplicate(String source, String sourceJobId) {
        return jobRepository.findBySourceAndSourceJobId(source, sourceJobId).isPresent();
    }
}
