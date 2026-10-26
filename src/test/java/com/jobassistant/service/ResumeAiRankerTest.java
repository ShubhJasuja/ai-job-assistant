package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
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
    @Test void improvementUsesCompleteEvidenceAndReturnsAnActualEdit() throws Exception {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var mapper=new ObjectMapper();
        var client=new ResumeAiRanker(true,"test-key","model",mapper,builder.build());
        String plan="{\"order\":[1],\"edits\":[{\"id\":1,\"text\":\"- Developed Java services\",\"evidenceIds\":[1]}]}";
        String response=mapper.writeValueAsString(Map.of("choices",List.of(Map.of("finish_reason","stop","message",Map.of("content",plan)))));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("completeResume")))
            .andRespond(withSuccess(response,MediaType.APPLICATION_JSON));
        String original="Example developer\n- Created Java services";
        assertEquals("Example developer\n- Developed Java services",ResumeRevision.apply(original,client.improve(original,"Required Java services"),true).text());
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
}
