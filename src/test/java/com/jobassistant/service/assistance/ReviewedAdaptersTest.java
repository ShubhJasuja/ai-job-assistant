package com.jobassistant.service.assistance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.Job;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.mock.env.MockEnvironment;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;

class ReviewedAdaptersTest {
    HttpServer server;String origin;AtomicInteger posts=new AtomicInteger();AtomicInteger unexpected=new AtomicInteger();AtomicReference<String> received=new AtomicReference<>("");AtomicReference<String> key=new AtomicReference<>();
    String html="""
      <!doctype html><html><body><form data-pathwise-application method="post" action="/apply/application" enctype="multipart/form-data">
      <input name="full_name" required><input name="email" type="email" required><input name="phone"><textarea name="cover_letter"></textarea>
      <input name="_csrf" type="hidden" value="fixture-token"><input name="answer_work_authorization" required><input type="file" name="resume" accept=".txt" required><button type="submit">Send application</button></form></body></html>
      """;
    int postStatus=200;String postBody="<main data-pathwise-receipt=\"fixture-001\">Application received</main>";boolean redirect;
    @BeforeEach void start()throws Exception{
        server=HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),0);origin="http://127.0.0.1:"+server.getAddress().getPort();
        server.createContext("/apply/application",exchange->{
            if(exchange.getRequestMethod().equals("POST")){posts.incrementAndGet();received.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));key.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));}
            String response=exchange.getRequestMethod().equals("POST")?postBody:html;int status=exchange.getRequestMethod().equals("POST")?postStatus:200;
            if(redirect){exchange.getResponseHeaders().set("Location",origin+"/secret");status=302;}
            exchange.getResponseHeaders().set("Content-Type","text/html; charset=utf-8");byte[] bytes=response.getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });server.createContext("/secret",exchange->{unexpected.incrementAndGet();exchange.sendResponseHeaders(200,-1);exchange.close();});server.start();
    }
    @AfterEach void stop(){server.stop(0);}
    ApplicationAdapterRegistry registry(String mode){
        var properties=new ApplicationAssistanceProperties();properties.setEnabled(true);var target=new ApplicationAssistanceProperties.Target();target.setId("fixture");target.setSource("fixture");target.setOrigin(origin);target.setPathPrefix("/apply/");target.setMode(mode);target.setAuthorizationReference("Owned local integration fixture");properties.setTargets(List.of(target));var env=new MockEnvironment();env.setActiveProfiles("test");return new ApplicationAdapterRegistry(properties,env,new ObjectMapper());
    }
    ReviewedApplication payload(String mode){byte[] bytes="Candidate\n- Managed invoices.".getBytes(StandardCharsets.UTF_8);return new ReviewedApplication(1L,"Fixture Employer","Operations analyst","fixture",origin+"/apply/application","fixture",mode,"Candidate","candidate@example.test","123",new ReviewedApplication.Attachment("resume.txt","text/plain",Base64.getEncoder().encodeToString(bytes),com.jobassistant.service.assistance.ApplicationPreparationService.hash(bytes),new String(bytes,StandardCharsets.UTF_8)),"Cover letter",Map.of("work_authorization","Answer supplied by user"),1L,null,null);}
    ReviewedApplication.Result browserSubmit(ApplicationAdapterRegistry registry,ReviewedApplication application,String attempt){try(var browser=new PermittedFormBrowser(registry.workerTarget(application),application)){var prepared=browser.prepare(s->{},p->{});if(!prepared.ready())return new ReviewedApplication.Result("USER_ACTION_REQUIRED",null,"Additional input required");return browser.submit(prepared.schemaHash(),attempt,s->{},p->{});}catch(Exception e){return new ReviewedApplication.Result("FAILED",null,"Fixture preparation failed");}}
    @Test void authorizedApiPostsExactSnapshotAndRequiresDefinitiveReceipt(){
        postBody="{\"status\":\"submitted\",\"receipt\":\"api-001\"}";var registry=registry("DIRECT_APPLY");
        var result=registry.submit(payload("DIRECT_APPLY"),"attempt-api-1");assertThat(result.status()).isEqualTo("SUBMITTED");assertThat(result.receipt()).isEqualTo("api-001");assertThat(posts.get()).isEqualTo(1);assertThat(key.get()).isEqualTo("attempt-api-1");assertThat(received.get()).contains("candidate@example.test","work_authorization","sha256");
        postBody="{\"status\":\"received\"}";assertThat(registry.submit(payload("DIRECT_APPLY"),"attempt-api-2").status()).isEqualTo("UNCERTAIN");
    }
    @Test void apiFailureAndRedirectNeverClaimSuccess(){
        postStatus=422;postBody="{\"status\":\"rejected\"}";var registry=registry("DIRECT_APPLY");assertThat(registry.submit(payload("DIRECT_APPLY"),"rejected").status()).isEqualTo("FAILED");
        redirect=true;assertThat(registry.submit(payload("DIRECT_APPLY"),"redirect").status()).isEqualTo("UNCERTAIN");assertThat(unexpected.get()).isZero();
    }
    @Test void permittedBrowserFillsUploadsSubmitsOnceAndChecksReceipt(){
        var registry=registry("ASSISTED_APPLY");var result=browserSubmit(registry,payload("ASSISTED_APPLY"),"browser-attempt");
        assertThat(result.status()).as(result.message()).isEqualTo("SUBMITTED");assertThat(result.receipt()).isEqualTo("fixture-001");assertThat(posts.get()).isEqualTo(1);assertThat(key.get()).isEqualTo("browser-attempt");assertThat(received.get()).contains("Candidate","Managed invoices.","Answer supplied by user","resume.txt");
    }
    @Test void unknownRequiredAnswersAndProtectedStepsPauseWithoutSubmitting(){
        html=html.replace("<button type=\"submit\">","<input name=\"salary_expectation\" required><button type=\"submit\">");var registry=registry("ASSISTED_APPLY");
        assertThat(browserSubmit(registry,payload("ASSISTED_APPLY"),"missing-answer").status()).isEqualTo("USER_ACTION_REQUIRED");assertThat(posts.get()).isZero();
        html="<input type=password name=password>";assertThat(browserSubmit(registry,payload("ASSISTED_APPLY"),"protected").status()).isEqualTo("USER_ACTION_REQUIRED");assertThat(posts.get()).isZero();
    }
    @Test void missingBrowserReceiptIsUncertainAndDoesNotRetry(){
        postBody="<main>Processing</main>";var result=browserSubmit(registry("ASSISTED_APPLY"),payload("ASSISTED_APPLY"),"no-receipt");assertThat(result.status()).isEqualTo("UNCERTAIN");assertThat(posts.get()).isEqualTo(1);
    }
    @Test void productionPolicyDeniesPrivateNetworksEncodedPathsAndUnapprovedOrigins()throws Exception{
        assertThatThrownBy(()->new SafeEmployerHttp(origin,"/apply/",false)).isInstanceOf(SecurityException.class);
        var policy=new SafeEmployerHttp("https://employer.example.com","/apply/",false);
        for(String address:List.of("127.0.0.1","10.0.0.1","169.254.169.254","172.16.0.1","192.168.0.1","100.64.0.1","::1","fc00::1","fe80::1","2001:db8::1"))assertThat(SafeEmployerHttp.publicAddress(InetAddress.getByName(address))).as(address).isFalse();
        assertThat(SafeEmployerHttp.publicAddress(InetAddress.getByName("8.8.8.8"))).isTrue();
        for(String url:List.of("https://employer.example.com.evil.test/apply/1","https://employer.example.com/apply/%2e%2e/private","file:///apply/1","https://user:password@employer.example.com/apply/1","https://employer.example.com:444/apply/1"))assertThatThrownBy(()->policy.validate(URI.create(url))).isInstanceOf(SecurityException.class);
        var localhost=new SafeEmployerHttp("https://localhost","/apply/",false);assertThatThrownBy(()->localhost.execute("GET",URI.create("https://localhost/apply/1"),null,"text/plain",Map.of())).hasMessageContaining("Private-network");
    }
}
