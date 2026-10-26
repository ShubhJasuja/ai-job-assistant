package com.jobassistant.service;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.net.URI;
import java.time.Instant;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.concurrent.ThreadLocalRandom;

final class JobSourceHttpClient {
    private static final java.util.concurrent.ConcurrentHashMap<URI,Instant> deferredUntil=new java.util.concurrent.ConcurrentHashMap<>();
    private JobSourceHttpClient() {}

    static RestClient create() {
        HttpClient client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(client);
        requestFactory.setReadTimeout(Duration.ofSeconds(45));
        return RestClient.builder().requestFactory(requestFactory).build();
    }

    static String get(RestClient client, URI uri) {
        Instant deferred=deferredUntil.get(uri);
        if(deferred!=null&&Instant.now().isBefore(deferred))throw new RestClientResponseException("Source cooldown active",429,"Too Many Requests",null,new byte[0],java.nio.charset.StandardCharsets.UTF_8);
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return client.get().uri(uri).header(HttpHeaders.ACCEPT_ENCODING,"gzip").exchange((request,response)->{
                    if(!response.getStatusCode().is2xxSuccessful())throw new RestClientResponseException("Source HTTP request failed",response.getStatusCode().value(),response.getStatusText(),response.getHeaders(),new byte[0],java.nio.charset.StandardCharsets.UTF_8);
                    java.io.InputStream input=response.getBody();
                    if("gzip".equalsIgnoreCase(response.getHeaders().getFirst(HttpHeaders.CONTENT_ENCODING)))input=new java.util.zip.GZIPInputStream(input);
                    byte[] body=input.readNBytes(32*1024*1024+1);
                    if(body.length>32*1024*1024)throw new IllegalStateException("Source payload exceeds 32 MB");
                    return new String(body,java.nio.charset.StandardCharsets.UTF_8);
                });
            } catch (RestClientResponseException exception) {
                int status = exception.getStatusCode().value();
                if ((status != 429 && status < 500) || attempt == 2) throw exception;
                Duration delay=retryDelay(exception.getResponseHeaders(),attempt);
                if(delay.compareTo(Duration.ofSeconds(2))>0){deferredUntil.put(uri,Instant.now().plus(delay));throw exception;}
                pause(delay);
            } catch (ResourceAccessException exception) {
                if (attempt == 2) throw exception;
                pause(retryDelay(null, attempt));
            } catch(org.springframework.web.client.RestClientException exception) {
                Throwable cause=exception;
                while(cause.getCause()!=null&&cause.getCause()!=cause)cause=cause.getCause();
                if(!(cause instanceof java.io.IOException)||attempt==2)throw exception;
                pause(retryDelay(null,attempt));
            }
        }
        throw new IllegalStateException("Job source request retries exhausted");
    }

    static Duration retryDelay(HttpHeaders headers, int attempt) {
        String retryAfter = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (retryAfter != null) {
            try {
                return Duration.ofSeconds(Math.max(0, Long.parseLong(retryAfter)));
            } catch (NumberFormatException ignored) {
                try {
                    long seconds = Duration.between(Instant.now(),
                            ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant())
                            .getSeconds();
                    return Duration.ofSeconds(Math.max(0, seconds));
                } catch (DateTimeParseException ignoredDate) {
                    return exponentialDelayWithJitter(attempt);
                }
            }
        }
        return exponentialDelayWithJitter(attempt);
    }

    private static Duration exponentialDelayWithJitter(int attempt) {
        long baseMillis = Math.min(2000, 250L << attempt);
        long jitterMillis = ThreadLocalRandom.current().nextLong(baseMillis / 2 + 1);
        return Duration.ofMillis(baseMillis + jitterMillis);
    }

    static void pause(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while retrying a job source request", exception);
        }
    }
}
