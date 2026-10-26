package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class JobSourceHttpClientTest {

    private static final URI SOURCE_URI = URI.create("https://jobs.example.test/feed");
    @Test void honorsLongRetryAfterByDeferringRatherThanRetryingEarly() {
        var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();var uri=URI.create("https://rate-limit.example.test/feed");
        server.expect(requestTo(uri)).andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withStatus(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS).header("Retry-After","120"));
        var client=builder.build();assertThrows(RestClientResponseException.class,()->JobSourceHttpClient.get(client,uri));
        assertThrows(RestClientResponseException.class,()->JobSourceHttpClient.get(client,uri));server.verify();
    }

    @Test
    void retriesTransientTransportFailureAndReturnsTheSuccessfulResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        server.expect(requestTo(SOURCE_URI)).andRespond(withException(new IOException("connection reset")));
        server.expect(requestTo(SOURCE_URI)).andRespond(withSuccess("feed", MediaType.TEXT_PLAIN));

        String response = JobSourceHttpClient.get(client, SOURCE_URI);

        assertThat(response).isEqualTo("feed");
        server.verify();
    }

    @Test
    void stopsAfterThreePersistentServerFailures() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        server.expect(times(3), requestTo(SOURCE_URI)).andRespond(withServerError());

        assertThrows(RestClientResponseException.class,
                () -> JobSourceHttpClient.get(client, SOURCE_URI));

        server.verify();
    }
}
