package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.security.DistributedRequestLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ResumeAiRankerTest {
    @Test void blockedSharedBudgetNeverSendsResumeDataToProvider() {
        var builder=RestClient.builder();
        var server=MockRestServiceServer.bindTo(builder).build();
        var budget=org.mockito.Mockito.mock(DistributedRequestLimiter.class);
        org.mockito.Mockito.when(budget.admit("resume-ai:minute",8,60_000))
            .thenReturn(new DistributedRequestLimiter.Decision(true,true,10));
        org.mockito.Mockito.when(budget.admit("resume-ai:day",80,86_400_000))
            .thenReturn(new DistributedRequestLimiter.Decision(true,false,500));
        var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build(),budget,8,80);
        var denied=assertThrows(ResponseStatusException.class,()->client.improve("- Built Java APIs.","Java"));
        assertEquals(429,denied.getStatusCode().value());
        assertTrue(denied.getReason().contains("daily"));

        org.mockito.Mockito.when(budget.admit("resume-ai:minute",8,60_000))
            .thenReturn(new DistributedRequestLimiter.Decision(false,false,5));
        assertEquals(503,assertThrows(ResponseStatusException.class,()->client.rank("- Built Java APIs.","Java")).getStatusCode().value());
        server.verify();
    }
    @Test void copiedRequirementsAreRejectedBeforeTheVerifierAndCannotRaiseRelevance() throws Exception {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var client = new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        String original = "- Built Java services for inventory.";
        String invented = "- Developed Java services for inventory, deployed nationwide.";
        String description = "Build Java services for inventory and deploy nationwide.";
        String plan = "{\"order\":[0],\"edits\":[{\"id\":0,\"text\":\"" + invented + "\",\"evidenceIds\":[0]}]}";
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andRespond(withSuccess(envelope(plan),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("absent from the cited resume evidence")))
            .andRespond(withSuccess(envelope(plan),MediaType.APPLICATION_JSON));
        assertEquals(422, assertThrows(ResponseStatusException.class, () -> client.improve(original,description)).getStatusCode().value());
        assertTrue(ResumeReview.compare(original,invented,description).improvement() <= 0);
        server.verify();
    }
    @Test void rateLimitHonorsProviderRetryAndDoesNotKeepSpendingRequests() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After","180").body("private provider error"));
        for(int attempt=0;attempt<2;attempt++){
            var error=assertThrows(ResponseStatusException.class,()->client.improve("- Developed Java services","Required Java services"));
            assertEquals(429,error.getStatusCode().value());assertTrue(error.getReason().contains("3 minutes"));assertFalse(error.getReason().contains("private"));
        }
        server.verify();
    }
    @Test void completeResumeIsSentOnceWithStableIdsInsteadOfDuplicatedEditableText()throws Exception{
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();var client=new ResumeAiRanker(true,"test-key","model",mapper,builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andExpect(request->{
            var body=mapper.readTree(((org.springframework.mock.http.client.MockClientHttpRequest)request).getBodyAsString());var data=mapper.readTree(body.at("/messages/1/content").asText());
            assertEquals(2,data.get("completeResume").size());assertEquals(1,data.at("/completeResume/1/id").asInt());assertFalse(data.has("editableLines"));assertEquals(1,data.at("/editableLineIds/0").asInt());
        }).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(ResponseStatusException.class,()->client.improve("Candidate Example\n- Developed Java services","Required Java services"));server.verify();
    }
    @Test void unchangedAiPlanGetsOneEvidenceGuidedCorrectionRatherThanSilentLocalFallback() throws Exception {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();
        var client=new ResumeAiRanker(true,"test-key","model",mapper,builder.build());
        String empty=mapper.writeValueAsString(Map.of("choices",List.of(Map.of("finish_reason","stop","message",Map.of("content","{\"order\":[0],\"edits\":[]}")))));
        String plan="{\"order\":[0],\"edits\":[{\"id\":0,\"text\":\"- Built Java RESTful APIs using Spring Boot.\",\"evidenceIds\":[0]}]}";
        String repaired=mapper.writeValueAsString(Map.of("choices",List.of(Map.of("finish_reason","stop","message",Map.of("content",plan)))));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andExpect(content().string(org.hamcrest.Matchers.containsString("completeResume"))).andRespond(withSuccess(empty,MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andExpect(content().string(org.hamcrest.Matchers.containsString("No substantively useful"))).andRespond(withSuccess(repaired,MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Independently verify")))
            .andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":0,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        String original="- Worked on a project where I used Java to build REST APIs using SpringBoot.";
        assertEquals("- Built Java RESTful APIs using Spring Boot.",ResumeRevision.apply(original,client.improve(original,"Required Spring Boot. Develop RESTful APIs."),true).text());server.verify();
    }
    @Test void improvementUsesCompleteEvidenceAndReturnsAnActualEdit() throws Exception {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();
        var client=new ResumeAiRanker(true,"test-key","model",mapper,builder.build());
        String plan="{\"order\":[1],\"edits\":[{\"id\":1,\"text\":\"- Implemented Java invoice data processing.\",\"evidenceIds\":[1]}]}";
        String response=mapper.writeValueAsString(Map.of("choices",List.of(Map.of("finish_reason","stop","message",Map.of("content",plan)))));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("completeResume")))
            .andRespond(withSuccess(response,MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":1,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        String original="Example developer\n- I wrote code in Java for processing invoice data.";
        assertEquals("Example developer\n- Implemented Java invoice data processing.",ResumeRevision.apply(original,client.improve(original,"Required Java services"),true).text());
        server.verify();
    }
    @Test void improvementReportsTruncationAndQuotaRatherThanFallback() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andRespond(withSuccess("{\"choices\":[{\"finish_reason\":\"length\"}]}",MediaType.APPLICATION_JSON));
        assertEquals(502,assertThrows(ResponseStatusException.class,()->client.improve("- Created Java services","Java services")).getStatusCode().value());
        server.reset();server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertEquals(429,assertThrows(ResponseStatusException.class,()->client.improve("- Created Java services","Java services")).getStatusCode().value());
    }
    @Test void mapsProviderJsonToExistingIdsWithoutSendingContactHeader() throws Exception {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();
        var client=new ResumeAiRanker(true,"test-key","openai/gpt-oss-20b",mapper,builder.build());
        String response=mapper.writeValueAsString(Map.of("choices",List.of(Map.of("finish_reason","stop","message",Map.of("content","{\"order\":[2,1]}")))));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andExpect(header("Authorization","Bearer test-key"))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private@example.test"))))
            .andRespond(withSuccess(response,MediaType.APPLICATION_JSON));
        assertEquals(List.of(2,1),client.rank("private@example.test\n- Reports\n- Invoices","Accountant"));server.verify();
    }
    @Test void quotaAndMalformedResponsesHaveSafeErrors() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("secret provider detail"));
        var error=assertThrows(ResponseStatusException.class,()->client.rank("- Original","Requirements"));assertEquals(429,error.getStatusCode().value());assertFalse(error.getMessage().contains("secret"));server.verify();
        server.reset();server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        assertEquals(502,assertThrows(ResponseStatusException.class,()->client.rank("- Original","Requirements")).getStatusCode().value());
    }
    @Test void disabledProviderMakesNoRequest() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
        var client=new ResumeAiRanker(false,"","model",new ObjectMapper(),builder.build());assertFalse(client.available());
        assertEquals(503,assertThrows(ResponseStatusException.class,()->client.rank("- Original","Requirements")).getStatusCode().value());server.verify();
    }
    private static String envelope(String content)throws Exception{return new ObjectMapper().writeValueAsString(Map.of("choices",List.of(Map.of("finish_reason","stop","message",Map.of("content",content)))));}
    @Test void contextualRewriteSurvivesSharedProcessingOnlyAfterIndependentEvidenceApproval()throws Exception{
        String original="Projects\n- Created REST endpoints.\n- Used Java and SpringBoot for a service backed by Postgres.";
        String replacement="- Implemented Java RESTful endpoints using Spring Boot and PostgreSQL.";
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();
        var client=new ResumeAiRanker(true,"test-key","model",mapper,builder.build());
        String plan=mapper.writeValueAsString(new ResumeRevision.Plan(List.of(1,2),List.of(new ResumeRevision.Edit(1,replacement,List.of(1,2)))));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope(plan),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("completeOriginal")))
            .andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":1,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        var checked=client.improve(original,"Requirements\nDevelop Java RESTful endpoints using Spring Boot and PostgreSQL.");
        String result=ResumeRevision.apply(original,checked,true).text();
        assertTrue(result.contains(replacement));assertEquals(Set.of(1),checked.verifiedIds());
        String withoutApproval=ResumeRevision.apply(original,new ResumeRevision.Plan(checked.order(),checked.edits()),true).text();
        assertEquals("- Created REST endpoints.",withoutApproval.split("\n")[1]);
        assertFalse(withoutApproval.contains(replacement));
        assertTrue(withoutApproval.contains("Spring Boot")); // Deterministic cleanup needs no semantic approval.
        assertNotNull(ResumeReview.compare(original,result,"Requirements\nDevelop Java RESTful endpoints using Spring Boot and PostgreSQL.").tailoredScore());server.verify();
    }
    @Test void rejectedAndCosmeticAiEditsNeverBecomeAFalseSuccessOrLocalFallback()throws Exception{
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        for(int attempt=0;attempt<2;attempt++){
            server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"order\":[0],\"edits\":[{\"id\":0,\"text\":\"- Developed Java services\",\"evidenceIds\":[0]}],\"verifiedIds\":[0]}"),MediaType.APPLICATION_JSON));
        }
        assertEquals(422,assertThrows(ResponseStatusException.class,()->client.improve("- Created Java services","Required Java services")).getStatusCode().value());server.verify();
    }
    @Test void providerCannotSupplyItsOwnSemanticApproval()throws Exception{
        var plan=new ObjectMapper().readValue("{\"order\":[0],\"edits\":[],\"verifiedIds\":[0]}",ResumeRevision.Plan.class);
        assertTrue(plan.verifiedIds().isEmpty());
    }
    @Test void failedEvidenceReviewDoesNotReturnTheUnverifiedRewrite()throws Exception{
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"order\":[0],\"edits\":[{\"id\":0,\"text\":\"- Implemented Java invoice data processing.\",\"evidenceIds\":[0]}]}"),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertEquals(429,assertThrows(ResponseStatusException.class,()->client.improve("- I wrote code in Java for processing invoice data.","Required Java invoice data processing")).getStatusCode().value());server.verify();
    }

    @Test void partialPlanRepairsRejectedEditsWithoutDiscardingApprovedRewrites()throws Exception{
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        String original="- I wrote code in Java for processing invoice data.\n- I wrote code in SQL for processing payroll data.";
        String first="{\"order\":[0,1],\"edits\":[{\"id\":0,\"text\":\"- Implemented Java invoice data processing.\",\"evidenceIds\":[0]},{\"id\":1,\"text\":\"- Implemented SQL payroll data processing using Docker.\",\"evidenceIds\":[1]}]}";
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope(first),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":0,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("actual source line")))
            .andRespond(withSuccess(envelope("{\"order\":[0,1],\"edits\":[{\"id\":1,\"text\":\"- Implemented SQL payroll data processing.\",\"evidenceIds\":[1]}]}"),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":1,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        var plan=client.improve(original,"Requirements: Java invoice data processing and SQL payroll data processing");
        assertEquals(Set.of(0,1),plan.verifiedIds());assertEquals("- Implemented Java invoice data processing.\n- Implemented SQL payroll data processing.",ResumeRevision.apply(original,plan,true).text());server.verify();
    }


    @Test void prefixAndSelfCitationAreRestoredBeforeEvidenceReviewWithoutChangingClaims()throws Exception{
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"order\":[0],\"edits\":[{\"id\":0,\"text\":\"Implemented Java invoice data processing.\",\"evidenceIds\":[]}]}"),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":0,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        String original="- I wrote code in Java for processing invoice data.";
        assertEquals("- Implemented Java invoice data processing.",ResumeRevision.apply(original,client.improve(original,"Required Java invoice data processing"),true).text());server.verify();
    }

    @Test void optionalRepairQuotaReturnsOnlyAlreadyReviewedEditsWithAnExplicitWarning()throws Exception{
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var client=new ResumeAiRanker(true,"test-key","model",new ObjectMapper(),builder.build());
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"order\":[0,1],\"edits\":[{\"id\":0,\"text\":\"- Implemented Java invoice processing.\",\"evidenceIds\":[0]},{\"id\":1,\"text\":\"- Implemented SQL payroll processing using Docker.\",\"evidenceIds\":[1]}]}"),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withSuccess(envelope("{\"reviews\":[{\"id\":0,\"grounded\":true,\"meaningful\":true}]}"),MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions")).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        var plan=client.improve("- I wrote code in Java for processing invoices.\n- I wrote code in SQL for processing payroll.","Requirements: Java invoice and SQL payroll processing");
        assertEquals(Set.of(0),plan.verifiedIds());assertFalse(plan.warnings().isEmpty());assertTrue(plan.warnings().getFirst().contains("partial draft"));
        assertFalse(plan.edits().stream().anyMatch(edit->edit.text().contains("Docker")));server.verify();
    }

}
