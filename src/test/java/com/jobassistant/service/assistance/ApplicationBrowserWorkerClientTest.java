package com.jobassistant.service.assistance;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.mock.env.MockEnvironment;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;

class ApplicationBrowserWorkerClientTest {
    HttpServer server;String origin;volatile boolean slow;
    final AtomicInteger posts=new AtomicInteger(),cookies=new AtomicInteger();
    final ApplicationAssistanceProperties properties=new ApplicationAssistanceProperties();
    ApplicationBrowserWorkerClient client;
    @BeforeEach void start()throws Exception{
        properties.setBrowserWorkerEnabled(true);var environment=new MockEnvironment();environment.setActiveProfiles("test");client=new ApplicationBrowserWorkerClient(properties,environment,new ObjectMapper().findAndRegisterModules());
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());origin="http://127.0.0.1:"+server.getAddress().getPort();
        server.createContext("/apply/application",e->{if(e.getRequestMethod().equals("POST"))posts.incrementAndGet();if(e.getRequestHeaders().getFirst("Cookie")!=null)cookies.incrementAndGet();if(slow)try{Thread.sleep(15000);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}String html="<form data-pathwise-application method=post action='/apply/application' enctype='multipart/form-data'><label>Full name<input name=full_name required></label><input name=email required><input name=resume type=file required><button type=submit>Send</button></form>";byte[] bytes=html.getBytes(StandardCharsets.UTF_8);e.getResponseHeaders().set("Content-Type","text/html");e.getResponseHeaders().set("Set-Cookie","fixture=private; HttpOnly");try{e.sendResponseHeaders(200,bytes.length);e.getResponseBody().write(bytes);}finally{e.close();}});server.start();
    }
    @AfterEach void stop(){server.stop(0);}
    ApplicationAdapterRegistry.Target target(){var config=new ApplicationAssistanceProperties.Target();config.setId("owned");config.setOrigin(origin);config.setPathPrefix("/apply/");return new ApplicationAdapterRegistry.Target(config,new SafeEmployerHttp(origin,"/apply/",true));}
    ReviewedApplication app(String name){byte[] bytes=(name+" verified text").getBytes(StandardCharsets.UTF_8);return new ReviewedApplication(1L,"Owned employer","Analyst","fixture",origin+"/apply/application","owned","ASSISTED_APPLY",name,"candidate@example.test","",new ReviewedApplication.Attachment("resume.txt","text/plain",Base64.getEncoder().encodeToString(bytes),ApplicationPreparationService.hash(bytes),name),null,Map.of(),1L,null,null);}
    @Test void separateProcessesKeepCandidateValuesAndCookiesIsolated(){var first=client.prepare(target(),app("Candidate A"),s->{},()->false);var second=client.prepare(target(),app("Candidate B"),s->{},()->false);assertThat(first.ready()).as(first.message()).isTrue();assertThat(second.ready()).as(second.message()).isTrue();assertThat(first.fields()).filteredOn(f->f.name().equals("full_name")).extracting(FormPreparation.Field::value).containsExactly("Candidate A");assertThat(second.fields()).filteredOn(f->f.name().equals("full_name")).extracting(FormPreparation.Field::value).containsExactly("Candidate B");assertThat(posts).hasValue(0);assertThat(cookies).hasValue(0);}
    @Test void hardTimeoutAndCancellationDoNotSubmit(){slow=true;properties.setWorkerTimeoutSeconds(5);long start=System.nanoTime();var result=client.prepare(target(),app("Candidate"),s->{},()->false);assertThat(result.status()).isEqualTo("FAILED");assertThat(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime()-start)).isLessThan(12);slow=false;var cancelled=client.prepare(target(),app("Candidate"),s->{},()->true);assertThat(cancelled.status()).isEqualTo("CANCELLED");assertThat(posts).hasValue(0);}
    @Test void disabledWorkerCannotOpenAForm(){properties.setBrowserWorkerEnabled(false);assertThat(client.prepare(target(),app("Candidate"),s->{},()->false).ready()).isFalse();assertThat(posts).hasValue(0);}
}
