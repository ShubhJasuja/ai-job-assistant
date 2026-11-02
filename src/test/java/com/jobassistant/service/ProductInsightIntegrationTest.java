package com.jobassistant.service;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class ProductInsightIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired JdbcTemplate db;
    @Autowired ProductInsightService insights;@Autowired org.springframework.context.ApplicationEventPublisher events;
    private String token;private Long owner;
    @BeforeEach void account()throws Exception{String email=UUID.randomUUID()+"@example.test";var response=mvc.perform(post("/api/v1/auth/register").with(r->{r.setRemoteAddr(UUID.randomUUID().toString());return r;}).contentType("application/json").content(json.writeValueAsBytes(Map.of("email",email,"password","Product-Feedback-Fixture1","name","Feedback fixture")))).andExpect(status().isOk()).andReturn();token=json.readTree(response.getResponse().getContentAsString()).get("accessToken").asText();owner=db.queryForObject("select id from users where email=?",Long.class,email);}
    private ResultActions consent(boolean enabled)throws Exception{return mvc.perform(put("/api/v1/product-insights/consent").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("enabled",enabled))));}
    private long count(){return db.queryForObject("select count(*) from product_usage_events where user_id=?",Long.class,owner);}
    @Test void eventsStartOffAreDailyDeduplicatedAndOnlySuccessfulExportsAreRecorded()throws Exception{
        mvc.perform(get("/api/v1/product-insights/consent").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        mvc.perform(post("/api/v1/product-insights/visit").header("Authorization","Bearer "+token)).andExpect(status().isNoContent());events.publishEvent(new ProductInsightService.ExportEvent(owner));assertThat(count()).isZero();
        consent(true).andExpect(status().isOk());for(int i=0;i<2;i++)mvc.perform(post("/api/v1/product-insights/visit").header("Authorization","Bearer "+token).contentType("application/json").content("{\"kind\":\"RESUME_EXPORT\",\"userId\":999}")).andExpect(status().isNoContent());assertThat(count()).isEqualTo(1);
        var resume=json.readTree(mvc.perform(post("/api/v1/resumes").header("Authorization","Bearer "+token).contentType("application/json").content("{\"title\":\"Private original\",\"content\":\"Asha Example\\nExperience\\n- Prepared supplier reports.\"}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String root="/api/v1/resumes/"+resume.get("id").asLong()+"/document/pdf";
        mvc.perform(get(root).param("revision","999").header("Authorization","Bearer "+token)).andExpect(status().isConflict());assertThat(count()).isEqualTo(1);
        mvc.perform(get(root).param("revision",resume.get("revision").asText()).header("Authorization","Bearer "+token)).andExpect(status().isOk());assertThat(count()).isEqualTo(2);
        mvc.perform(put("/api/v1/application-profile").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("name","Asha Example","email","asha@example.test","details",Map.of(),"defaultResumeId",resume.get("id").asLong(),"defaultResumeRevision",resume.get("revision").asLong(),"skills",List.of(),"confirmed",true)))).andExpect(status().isOk());assertThat(count()).isEqualTo(3);
        consent(false).andExpect(status().isOk());assertThat(count()).isZero();events.publishEvent(new ProductInsightService.ExportEvent(owner));assertThat(count()).isZero();
    }
    @Test void feedbackIsPrivateBoundedEscapedByTheClientAndRemovable()throws Exception{
        mvc.perform(get("/api/v1/product-insights")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/product-insights/metrics").header("Authorization","Bearer "+token)).andExpect(status().isForbidden());mvc.perform(get("/api/v1/product-insights/review").header("Authorization","Bearer "+token)).andExpect(status().isForbidden());
        var feedback=json.readTree(mvc.perform(post("/api/v1/product-insights/feedback").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("category","BUG","message","<script>private plain text</script>")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("feedback").get(0);
        String id=feedback.get("id").asText();assertThat(count()).isZero();
        mvc.perform(delete("/api/v1/product-insights/feedback/not-owned").header("Authorization","Bearer "+token)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/product-insights/feedback").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("category","BUG","message","x".repeat(2001))))).andExpect(status().isBadRequest());
        db.update("update users set role='ADMIN' where id=?",owner);try{mvc.perform(get("/api/v1/product-insights/metrics").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.feedbackMessages").isNumber());mvc.perform(get("/api/v1/product-insights/review").header("Authorization","Bearer "+token)).andExpect(status().isOk());}finally{db.update("update users set role='USER' where id=?",owner);}
        consent(false).andExpect(status().isOk()).andExpect(jsonPath("$.feedback[0].id").value(id));
        mvc.perform(delete("/api/v1/product-insights/feedback/"+id).header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.feedback").isEmpty());
    }
    @Test void concurrentServerEventsDeduplicateAndRetentionDeletesOldRecords()throws Exception{
        consent(true).andExpect(status().isOk());try(var pool=java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()){var tasks=new ArrayList<java.util.concurrent.Future<?>>();for(int i=0;i<4;i++)tasks.add(pool.submit(()->events.publishEvent(new ProductInsightService.ExportEvent(owner))));for(var task:tasks)task.get();}assertThat(count()).isEqualTo(1);
        db.update("update product_usage_events set event_day=? where user_id=?",java.sql.Date.valueOf(java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusDays(91)),owner);
        db.update("insert into product_feedback(id,user_id,category,message,created_at) values(?,?, 'BUG','Expired fixture',?)",UUID.randomUUID().toString(),owner,java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(181))));
        insights.prune();assertThat(count()).isZero();assertThat(db.queryForObject("select count(*) from product_feedback where user_id=?",Long.class,owner)).isZero();
    }
}
