package com.jobassistant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.Job;
import com.jobassistant.enums.RemoteStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class GreenhouseJobSource implements JobSource {
    private static final Logger logger = LoggerFactory.getLogger(GreenhouseJobSource.class);
    private static final Pattern BOARD_ID = Pattern.compile("[A-Za-z0-9_-]{1,100}");
    private final JobSourceProperties properties;
    private final JobSkillNormalizer skills;
    private final RestClient client = JobSourceHttpClient.create();
    private final ObjectMapper mapper;
    private final JobSourceHealthRegistry health;

    public GreenhouseJobSource(JobSourceProperties properties, JobSkillNormalizer skills, ObjectMapper mapper) {
        this(properties,skills,mapper,new JobSourceHealthRegistry());
    }
    @org.springframework.beans.factory.annotation.Autowired
    public GreenhouseJobSource(JobSourceProperties properties,JobSkillNormalizer skills,ObjectMapper mapper,JobSourceHealthRegistry health) {
        this.properties = properties;
        this.skills = skills;
        this.mapper = mapper;
        this.health=health;
    }

    @Override
    public String getSourceName() { return "greenhouse"; }

    @Override
    public List<Job> fetch() {
        return fetchResult().jobs();
    }

    @Override
    public JobSourceFetchResult fetchResult() {
        List<Job> retained=new ArrayList<>();return scan(retained::addAll,retained);
    }
    @Override public JobSourceFetchResult fetchIncrementally(java.util.function.Consumer<List<Job>> sink){return scan(sink,List.of());}
    private JobSourceFetchResult scan(java.util.function.Consumer<List<Job>> sink,List<Job> retained){
        int successfulBoards = 0;
        int failedBoards = 0;
        boolean complete = !properties.getGreenhouseBoards().isEmpty();
        java.util.Set<String> completed=new java.util.HashSet<>();
        for (String configuredBoard : properties.getGreenhouseBoards()) {
            List<Job> jobs=new ArrayList<>();
            String[] boardConfig = configuredBoard.split("=", 2);
            String boardId = boardConfig[0].trim();
            String company = boardConfig.length == 2 ? boardConfig[1].trim() : boardId;
            if (!BOARD_ID.matcher(boardId).matches() || company.isBlank()) {
                logger.warn("Skipping invalid Greenhouse board configuration");
                complete = false;
                failedBoards++;
                continue;
            }
            try {
                boolean boardComplete=true;
                String body = JobSourceHttpClient.get(client,
                        java.net.URI.create("https://boards-api.greenhouse.io/v1/boards/" + boardId + "/jobs?content=true"));
                JsonNode root = mapper.readTree(body);
                JsonNode listings = root.path("jobs");
                if (!listings.isArray()) {
                    failedBoards++;
                    complete = false;
                    logger.warn("Greenhouse returned an invalid postings list for board {}", boardId);
                    continue;
                }
                successfulBoards++;
                for (int index = 0; index < listings.size(); index++) {
                    try {
                        Job job = toJob(listings.get(index), boardId, company);
                        if (job != null) jobs.add(job);
                        else {complete = false;boardComplete=false;}
                    } catch (RuntimeException exception) {
                        complete = false;
                        boardComplete=false;
                        logger.warn("Skipping malformed Greenhouse listing for board {} at index {} ({})",
                                boardId, index, exception.getClass().getSimpleName());
                    }
                }
                if(boardComplete){completed.add(boardId);health.recordSuccess("greenhouse:"+boardId);}else health.recordIncomplete("greenhouse:"+boardId);
            } catch (Exception exception) {
                health.recordFailure("greenhouse:"+boardId,failureType(exception));
                failedBoards++;
                complete = false;
                logger.warn("Greenhouse board fetch failed for board {} ({})",
                        boardId, failureType(exception));
            }
            sink.accept(jobs);
        }
        if (!properties.getGreenhouseBoards().isEmpty() && successfulBoards == 0 && failedBoards > 0) {
            throw new IllegalStateException("No configured Greenhouse board could be fetched");
        }
        return new JobSourceFetchResult(retained, complete && failedBoards == 0
                && successfulBoards == properties.getGreenhouseBoards().size(),
                !properties.getGreenhouseBoards().isEmpty(),completed);
    }

    Job toJob(JsonNode listing, String boardId, String company) {
        String title = text(listing, "title");
        String id = text(listing, "id");
        if (title.isBlank() || id.isBlank()) return null;
        String location = listing.path("location").path("name").asText("");
        String description = JobText.cleanHtml(text(listing, "content"));
        String applicationUrl = text(listing, "absolute_url");
        LocalDate posted = parseDate(text(listing, "first_published"));
        java.time.LocalDateTime sourceUpdatedAt = parseTimestamp(text(listing, "updated_at"));
        Job job = Job.builder()
                .title(title)
                .company(company)
                .location(location)
                .remoteStatus(JobText.remoteStatus(location + " " + title))
                .employmentType(employmentType(listing))
                .description(description)
                .applicationUrl(applicationUrl)
                .source(getSourceName())
                .sourceJobId(boardId + ":" + id)
                .postedDate(posted)
                .sourceUpdatedAt(sourceUpdatedAt)
                .build();
        JobPublication.apply(job,text(listing,"first_published"));
        job.setSalaryDisplay(JobCompensation.greenhouse(listing));
        if(job.getSalaryDisplay()==null)job.setSalaryDisplay(JobCompensation.description(description));
        skills.apply(job, List.of(), title, description);
        return job;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? "" : value.asText("").trim();
    }

    static String employmentType(JsonNode listing) {
        String title=listing.path("title").asText("");
        StringBuilder supplied=new StringBuilder();
        for(JsonNode metadata:listing.path("metadata")) {
            String name=metadata.path("name").asText("").trim().toLowerCase(java.util.Locale.ROOT);
            if(List.of("employment type","employment_type","job type","job_type","commitment").contains(name)) {
                JsonNode value=metadata.path("value");
                if(value.isTextual()) supplied.append(' ').append(value.asText());
                else if(value.isArray()) for(JsonNode part:value) if(part.isTextual()) supplied.append(' ').append(part.asText());
            }
        }
        // Company boilerplate may mention interns or contractors for an unrelated role.
        return JobText.employmentType(title,supplied.toString());
    }

    private LocalDate parseDate(String value) {
        if (value.isBlank()) return null;
        try {
            return Instant.parse(value).atZone(java.time.ZoneOffset.UTC).toLocalDate();
        } catch (RuntimeException ignored) {
            try {
                return LocalDate.parse(value.substring(0, 10));
            } catch (RuntimeException ignoredAgain) {
                return null;
            }
        }
    }

    private java.time.LocalDateTime parseTimestamp(String value) {
        if (value.isBlank()) return null;
        try {
            return OffsetDateTime.parse(value).toInstant()
                    .atZone(java.time.ZoneOffset.UTC).toLocalDateTime();
        } catch (RuntimeException exception) {
            try {
                return Instant.parse(value).atZone(java.time.ZoneOffset.UTC).toLocalDateTime();
            } catch (RuntimeException ignored) {
                return null;
            }
        }
    }

    private String failureType(Exception exception) {
        if (exception instanceof org.springframework.web.client.RestClientResponseException responseException) {
            return "HTTP " + responseException.getStatusCode().value();
        }
        return exception.getClass().getSimpleName();
    }
}
