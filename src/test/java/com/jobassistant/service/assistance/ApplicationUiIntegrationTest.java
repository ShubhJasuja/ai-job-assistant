package com.jobassistant.service.assistance;

import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.*;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.assertj.core.api.Assertions.*;
import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/** Opt-in real frontend + servlet + database + owned employer fixture. Never uses real employer sites. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"resume-ai.enabled=false","resume-pdf.enabled=true","ai.enabled=false"})
@ActiveProfiles("test")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@EnabledIfSystemProperty(named="application.ui.integration",matches="true")
class ApplicationUiIntegrationTest {
    @org.springframework.beans.factory.annotation.Autowired ApplicationAssistanceProperties assistance;
    // The bounded worker may run for 90 seconds; allow its deadline plus status polling, not only 60s.
    private double workerCompletionTimeout(){return (Math.min(120,Math.max(5,assistance.getWorkerTimeoutSeconds()))+15)*1000d;}
    static HttpServer fixture;static String origin;static final AtomicInteger posts=new AtomicInteger();
    @LocalServerPort int port;
    @Autowired TestRestTemplate rest;
    @Autowired UserRepository users;@Autowired JobRepository jobs;@Autowired ResumeRepository resumes;
    @Autowired ApplicationRepository applications;
    @DynamicPropertySource static void configure(DynamicPropertyRegistry registry)throws Exception{
        String database="application_ui_"+UUID.randomUUID().toString().replace("-","");registry.add("spring.datasource.url",()->"jdbc:h2:mem:"+database+";DB_CLOSE_DELAY=-1;MODE=PostgreSQL");
        fixture=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);origin="http://127.0.0.1:"+fixture.getAddress().getPort();
        fixture.createContext("/apply/",exchange->{
            boolean api=exchange.getRequestURI().getPath().endsWith("api");String response;
            if(exchange.getRequestMethod().equals("POST")){
                String body=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
                if(!body.contains("Candidate")||(!body.contains("Reconciled invoices")&&!api)){exchange.sendResponseHeaders(422,-1);exchange.close();return;}
                posts.incrementAndGet();response=api?"{\"status\":\"submitted\",\"receipt\":\"owned-api-001\"}":"<main data-pathwise-receipt=\"owned-browser-001\">Application received</main>";
            }else response="<html><form data-pathwise-application method=post action='/apply/browser' enctype='multipart/form-data'><input name=full_name required><input name=email required type=email><input name=resume required type=file accept='.txt,.pdf'><button type=submit>Submit application</button></form></html>";
            byte[] bytes=response.getBytes(StandardCharsets.UTF_8);exchange.getResponseHeaders().set("Content-Type",api?"application/json":"text/html; charset=utf-8");exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });
        Path root=Path.of("frontend/dist").toAbsolutePath().normalize();
        fixture.createContext("/",exchange->{
            Path path=root.resolve(exchange.getRequestURI().getPath().substring(1)).normalize();
            if(!path.startsWith(root)){exchange.sendResponseHeaders(403,-1);exchange.close();return;}
            if(!Files.isRegularFile(path))path=root.resolve("index.html");
            String name=path.getFileName().toString();String type=name.endsWith(".js")?"text/javascript":name.endsWith(".css")?"text/css":name.endsWith(".woff2")?"font/woff2":"text/html";
            byte[] bytes=Files.readAllBytes(path);exchange.getResponseHeaders().set("Content-Type",type);exchange.sendResponseHeaders(200,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });fixture.start();
        registry.add("application-assistance.enabled",()->true);
        registry.add("application-assistance.browser-worker-enabled",()->true);
        for(int i=0;i<2;i++){int n=i;String prefix="application-assistance.targets["+n+"].";
            registry.add(prefix+"id",()->n==0?"owned-api":"owned-browser");registry.add(prefix+"source",()->n==0?"fixture-api":"fixture-browser");
            registry.add(prefix+"mode",()->n==0?"DIRECT_APPLY":"ASSISTED_APPLY");registry.add(prefix+"origin",()->origin);registry.add(prefix+"path-prefix",()->"/apply/");registry.add(prefix+"authorization-reference",()->"Owned integration fixture only");
        }
    }
    @AfterAll static void stop(){if(fixture!=null)fixture.stop(0);}
    @ParameterizedTest @ValueSource(strings={"api","browser"})
    void exactReviewedApplicationIsSubmittedOnceAndReceiptPersists(String mode)throws Exception{
        runWorkflow(mode);
    }
    @Test void fillOnlyWorkerReportsActualPdfFieldsAndManualContinuationNeverSubmits()throws Exception{
        runWorkflow("fill");
    }
    void runWorkflow(String mode)throws Exception{
        posts.set(0);String email="ui-"+UUID.randomUUID()+"@example.test";
        var registration=rest.postForEntity("/api/v1/auth/register",Map.of("email",email,"password","Fixture-Password123","name","Candidate"),Map.class);
        org.assertj.core.api.Assertions.assertThat(registration.getStatusCode().is2xxSuccessful()).isTrue();
        String token=(String)registration.getBody().get("accessToken");User user=users.findByEmail(email).orElseThrow();
        boolean fillOnly=mode.equals("fill");String source=fillOnly?"browser":mode;
        String tex=fillOnly?Files.readString(Path.of("src/test/resources/resume-template.tex")):null;
        Resume resume=resumes.saveAndFlush(Resume.builder().user(user).title("Invoice resume").content(fillOnly?com.jobassistant.service.LatexTemplate.extract(tex):"Candidate\n- Reconciled invoices.").format(fillOnly?"LATEX":"TEXT").latexSource(tex).build());
        Job job=jobs.saveAndFlush(Job.builder().title("Owned "+mode+" analyst").company("Owned employer "+mode).location("Hyderabad, India").description("Invoice reconciliation.").source("fixture-"+source).sourceJobId(UUID.randomUUID().toString()).applicationUrl(origin+"/apply/"+source).build());
        var seedHeaders=new org.springframework.http.HttpHeaders();seedHeaders.setBearerAuth(token);
        var seed=rest.postForEntity("/api/v1/application-assistance/drafts",new org.springframework.http.HttpEntity<>(Map.of("jobId",job.getId(),"name","Candidate","email",email,"phone","","details",Map.of(),"answers",Map.of(),"format","TEXT","resumeId",resume.getId()),seedHeaders),Map.class);
        org.assertj.core.api.Assertions.assertThat(seed.getStatusCode().is2xxSuccessful()).isTrue();
        try(Playwright playwright=Playwright.create(new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD","1")));Browser browser=playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));BrowserContext context=browser.newContext(new Browser.NewContextOptions().setReducedMotion(ReducedMotion.REDUCE).setRecordVideoDir(Path.of("target/application-ui/video")).setRecordVideoSize(1280,720))){
            context.addInitScript("localStorage.setItem('jwt_token','"+token+"')");
            context.route("**/api/v1/**",route->{
                Request request=route.request();String url="http://127.0.0.1:"+port+URI.create(request.url()).getRawPath();String query=URI.create(request.url()).getRawQuery();if(query!=null)url+="?"+query;
                var headers=new HashMap<>(request.headers());headers.remove("origin");
                var options=RequestOptions.create().setMethod(request.method());headers.forEach(options::setHeader);if(request.postDataBuffer()!=null)options.setData(request.postDataBuffer());
                if(request.method().equals("POST")&&URI.create(url).getPath().equals("/api/v1/application-assistance/drafts")){
                    // The browser client allows 100 seconds for saving a draft with a compiled attachment.
                    options.setTimeout(100_000);
                }
                APIResponse response=context.request().fetch(url,options);
                try{
                    if(response.status()>=400)System.out.println("Fixture API "+request.method()+" "+URI.create(url).getPath()+" returned "+response.status());
                    route.fulfill(new Route.FulfillOptions().setResponse(response));
                }finally{response.dispose();}
            });
            Page page=context.newPage();page.onPageError(error->System.out.println("Fixture page error: "+error));
            try{page.navigate(origin+"/#Applications");
            page.locator(".tracker-row").first().click();
            page.getByText("Saved materials and automation history",new Page.GetByTextOptions().setExact(true)).click();
            page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("View saved application materials")).click();
            page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName(mode.equals("api")?"← Edit application":"Edit details")).click();
            page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("Continue to documents →")).click();
            page.getByLabel("Resume attachment",new Page.GetByLabelOptions().setExact(true)).selectOption("r:"+resume.getId());
            if(fillOnly)page.getByLabel("Attachment format",new Page.GetByLabelOptions().setExact(true)).selectOption("PDF");
            page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("Save and review application →")).click();
            if(!mode.equals("api")){
                Locator consent=page.getByLabel("I authorize filling this permitted form with the reviewed details and attachment. This does not submit an application.");
                if(fillOnly)consent.check(new Locator.CheckOptions().setTimeout(100_000));
                else consent.check();
                page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("Automatically fill permitted form")).click();
                assertThat(page.getByRole(AriaRole.HEADING,new Page.GetByRoleOptions().setName("Actual form results"))).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(workerCompletionTimeout()));
                org.assertj.core.api.Assertions.assertThat(posts.get()).isZero();
            }
            if(fillOnly){
                assertThat(page.locator(".actual-form-report")).containsText("resume.pdf");
                Files.createDirectories(Path.of("target/application-ui"));page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/application-ui/stage1-review.png")).setFullPage(true));
                page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("Continue manually · no automatic submission")).click();
                assertThat(page.getByRole(AriaRole.HEADING,new Page.GetByRoleOptions().setName("Your next step needs you"))).isVisible();
                assertThat(page.locator(".preparation-outcome")).containsText("filled state is not shared");
                org.assertj.core.api.Assertions.assertThat(posts.get()).isZero();
                org.assertj.core.api.Assertions.assertThat(applications.findByUserId(user.getId()).getFirst().getStatus().name()).isNotEqualTo("APPLIED");
                page.setViewportSize(390,844);org.assertj.core.api.Assertions.assertThat((Boolean)page.evaluate("document.documentElement.scrollWidth<=innerWidth")).isTrue();
                org.assertj.core.api.Assertions.assertThat((Boolean)page.locator(".preparation-steps>span").evaluateAll("els=>els.length===6&&els.every(el=>{const r=el.getBoundingClientRect();return r.left>=0&&r.right<=innerWidth;})")).isTrue();
                page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/application-ui/stage1-manual-mobile.png")).setFullPage(true));
                return;
            }
            Locator submit=page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("Approve and Submit").setExact(true));assertThat(submit).isDisabled();
            page.getByLabel("I reviewed the destination, candidate details, screening answers and exact resume attachment.").check();submit.click();
            assertThat(page.getByRole(AriaRole.HEADING,new Page.GetByRoleOptions().setName("Employer receipt confirmed"))).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(workerCompletionTimeout()));
            org.assertj.core.api.Assertions.assertThat(posts.get()).isEqualTo(1);
            }catch(RuntimeException|AssertionError failure){Files.createDirectories(Path.of("target/application-ui"));page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/application-ui/"+mode+"-failure.png")).setFullPage(true));Files.writeString(Path.of("target/application-ui/"+mode+"-failure.html"),page.content());throw failure;}
            var app=applications.findByUserId(user.getId()).getFirst();org.assertj.core.api.Assertions.assertThat(app.getSubmissionReceipt()).isEqualTo("owned-"+mode+"-001");
            org.assertj.core.api.Assertions.assertThat(app.getStatus().name()).isEqualTo("APPLIED");
            Files.createDirectories(Path.of("target/application-ui"));page.screenshot(new Page.ScreenshotOptions().setPath(Path.of("target/application-ui/"+mode+"-confirmed.png")).setFullPage(true));
            page.reload();page.locator(".kanban-card:visible, .tracker-row:visible").first().click();page.getByText("Saved materials and automation history",new Page.GetByTextOptions().setExact(true)).click();page.getByRole(AriaRole.BUTTON,new Page.GetByRoleOptions().setName("View saved application materials")).click();
            assertThat(page.getByRole(AriaRole.HEADING,new Page.GetByRoleOptions().setName("Employer receipt confirmed"))).isVisible();
            org.assertj.core.api.Assertions.assertThat(posts.get()).isEqualTo(1);
        }
    }
}
