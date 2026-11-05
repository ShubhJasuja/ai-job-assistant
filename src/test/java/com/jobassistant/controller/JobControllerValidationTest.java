package com.jobassistant.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.exception.GlobalExceptionHandler;
import com.jobassistant.service.JobService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.*;
import java.util.stream.Stream;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class JobControllerValidationTest {
    private final JobService service=mock(JobService.class);
    private final ObjectMapper json=new ObjectMapper();
    private MockMvc mvc;
    @BeforeEach void setup(){mvc=MockMvcBuilders.standaloneSetup(new JobController(service)).setControllerAdvice(new GlobalExceptionHandler()).build();}

    @Test void formerlyUnreachableOffsetsAreAcceptedAndTheLastPageDoesNotAdvertiseAnother() throws Exception {
        var first = com.jobassistant.dto.JobSearchPage.atOffset(List.of("job"), 10_700, 10_008);
        org.junit.jupiter.api.Assertions.assertTrue(first.hasNext());
        var last = com.jobassistant.dto.JobSearchPage.atOffset(List.of("job"), 200_000, com.jobassistant.dto.JobSearchPage.MAX_OFFSET);
        org.junit.jupiter.api.Assertions.assertFalse(last.hasNext());
        mvc.perform(get("/api/v1/jobs/search").param("offset","10008")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/jobs/search").param("offset","100001")).andExpect(status().isBadRequest());
    }

    static Stream<Arguments> oversizedFields(){return Stream.of(
        Arguments.of("title","x".repeat(513)),Arguments.of("company","x".repeat(256)),
        Arguments.of("location","x".repeat(4001)),Arguments.of("employmentType","x".repeat(51)),
        Arguments.of("applicationUrl","x".repeat(1025)),Arguments.of("sourceJobId","x".repeat(256)),
        Arguments.of("description","x".repeat(200001)),Arguments.of("skills",List.of("x".repeat(256))),
        Arguments.of("skills",Collections.nCopies(101,"Java"))
    );}
    @ParameterizedTest @MethodSource("oversizedFields")
    void oversizedFieldsFailBeforeCreateOrUpdate(String field,Object value)throws Exception{
        var body=new HashMap<String,Object>();body.put("title","Developer");body.put("company","Owned fixture");body.put(field,value);
        for(var request:List.of(post("/api/v1/jobs"),put("/api/v1/jobs/1")))
            mvc.perform(request.contentType("application/json").content(json.writeValueAsBytes(body)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(field)));
        verifyNoInteractions(service);
    }
    @Test void exactStorageAndCollectionLimitsRemainAcceptedWithoutTruncation()throws Exception{
        var body=Map.of("title","t".repeat(512),"company","c".repeat(255),"location","l".repeat(4000),
            "employmentType","e".repeat(50),"applicationUrl","https://example.test/"+"p".repeat(1003),
            "sourceJobId","i".repeat(255),"description","d".repeat(200000),"skills",Collections.nCopies(100,"s".repeat(255)));
        mvc.perform(post("/api/v1/jobs").contentType("application/json").content(json.writeValueAsBytes(body))).andExpect(status().isCreated());
        mvc.perform(put("/api/v1/jobs/1").contentType("application/json").content(json.writeValueAsBytes(body))).andExpect(status().isOk());
        verify(service).createJob(argThat(request->request.getTitle().length()==512&&request.getLocation().length()==4000&&request.getSkills().size()==100));
        verify(service).updateJob(eq(1L),argThat(request->request.getDescription().length()==200000&&request.getApplicationUrl().length()==1024));
    }

    @Test void realServiceErrorsUseSafeConflictNotFoundAndBadRequestResponses()throws Exception{
        var repository=mock(com.jobassistant.repository.JobRepository.class);
        when(repository.findBySourceAndSourceJobId(anyString(),anyString())).thenReturn(Optional.of(new com.jobassistant.entity.Job()));
        var actual=new JobService(repository,new com.jobassistant.ingestion.ManualJobIngestion(),new com.jobassistant.service.JobSkillNormalizer());
        var http=MockMvcBuilders.standaloneSetup(new JobController(actual)).setControllerAdvice(new GlobalExceptionHandler()).build();
        byte[] body=json.writeValueAsBytes(Map.of("title","Developer","company","Owned fixture"));
        http.perform(post("/api/v1/jobs").contentType("application/json").content(body)).andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("Duplicate job: same source and sourceJobId already exists"));
        http.perform(put("/api/v1/jobs/1").contentType("application/json").content(body)).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Job not found"));
        http.perform(delete("/api/v1/jobs/1")).andExpect(status().isNotFound());
        http.perform(get("/api/v1/jobs/suggestions").param("query","java").param("field","unsupported")).andExpect(status().isBadRequest());
        verify(repository,never()).save(any());
    }
}
