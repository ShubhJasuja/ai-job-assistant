package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.http.MediaType;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class LeverStreamingTest {
    @Test void successfulBoardsPublishBeforeTheNextRequestAndReconcileIndependentlyOfAnUnavailableBoard(){
        var properties=new JobSourceProperties();properties.setLeverSites(List.of("owned=Owned fixture","unavailable=Unavailable fixture"));
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var published=new ArrayList<com.jobassistant.entity.Job>();
        server.expect(requestTo("https://api.lever.co/v0/postings/owned?skip=0&limit=100&mode=json")).andRespond(withSuccess("[{\"id\":\"1\",\"text\":\"Finance analyst\",\"categories\":{\"location\":\"Pune, India\"}}]",MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://api.lever.co/v0/postings/unavailable?skip=0&limit=100&mode=json")).andExpect(request->assertThat(published).hasSize(1)).andRespond(withResourceNotFound());
        var health=new JobSourceHealthRegistry();var source=new LeverJobSource(properties,new JobSkillNormalizer(),new ObjectMapper(),health,builder.build());
        var result=source.fetchIncrementally(published::addAll);assertThat(result.jobs()).isEmpty();assertThat(result.complete()).isFalse();assertThat(result.completePartitions()).containsExactly("owned");assertThat(health.snapshot().get("lever:owned").status()).isEqualTo("UP");assertThat(health.snapshot().get("lever:unavailable").status()).isEqualTo("DOWN");server.verify();
    }
}
