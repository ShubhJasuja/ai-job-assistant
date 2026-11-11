package com.jobassistant.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.repository.*;
import com.jobassistant.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import jakarta.mail.internet.MimeMessage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real SMTP protocol against an owned loopback mailbox. Never sends to external recipients. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT) @AutoConfigureMockMvc @ActiveProfiles("test")
class AccountRecoveryIntegrationTest {
    private static final String RESET_SUBJECT = "Reset your Pathwise password";
    private static final String VERIFICATION_SUBJECT = "Verify your Pathwise email address";
    static final BlockingQueue<String> inbox=new LinkedBlockingQueue<>();
    static volatile boolean rejectMail;
    static ServerSocket smtp;
    static ExecutorService server;
    static com.sun.net.httpserver.HttpServer website;
    static String webOrigin;
    static volatile int apiPort;
    @org.springframework.boot.test.web.server.LocalServerPort int port;
    @DynamicPropertySource static void properties(DynamicPropertyRegistry properties)throws Exception{
        website=com.sun.net.httpserver.HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);webOrigin="http://127.0.0.1:"+website.getAddress().getPort();
        var http=java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).build();
        website.createContext("/",exchange->{try{
            String path=exchange.getRequestURI().toString();
            if(path.startsWith("/api/")){
                var request=java.net.http.HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+apiPort+path)).timeout(java.time.Duration.ofSeconds(15));
                for(String header:List.of("Content-Type","Authorization","Cookie","Origin","Sec-Fetch-Site")){String value=exchange.getRequestHeaders().getFirst(header);if(value!=null)request.header(header,value);}
                request.method(exchange.getRequestMethod(),java.net.http.HttpRequest.BodyPublishers.ofByteArray(exchange.getRequestBody().readAllBytes()));
                var response=http.send(request.build(),java.net.http.HttpResponse.BodyHandlers.ofByteArray());
                for(String header:List.of("Content-Type","Set-Cookie","Cache-Control"))for(String value:response.headers().allValues(header))exchange.getResponseHeaders().add(header,value);
                exchange.sendResponseHeaders(response.statusCode(),response.body().length);exchange.getResponseBody().write(response.body());
            }else{
                var root=java.nio.file.Path.of("frontend/dist").toAbsolutePath().normalize();var file=root.resolve(exchange.getRequestURI().getPath().substring(1)).normalize();
                if(!file.startsWith(root)){exchange.sendResponseHeaders(403,-1);return;}if(!java.nio.file.Files.isRegularFile(file))file=root.resolve("index.html");
                String name=file.getFileName().toString();exchange.getResponseHeaders().set("Content-Type",name.endsWith(".js")?"text/javascript":name.endsWith(".css")?"text/css":name.endsWith(".woff2")?"font/woff2":"text/html");
                byte[] body=java.nio.file.Files.readAllBytes(file);exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);
            }
        }catch(Exception failure){exchange.sendResponseHeaders(500,-1);}finally{exchange.close();}});website.start();
        smtp=new ServerSocket(0,10,InetAddress.getByName("127.0.0.1"));server=Executors.newSingleThreadExecutor();
        server.submit(()->{while(!smtp.isClosed())try(var socket=smtp.accept()){
            socket.setSoTimeout(5000);var input=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8));
            var output=new PrintWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8),true);
            output.print("220 owned-mailbox ESMTP\r\n");output.flush();String line;
            while((line=input.readLine())!=null){String command=line.toUpperCase(Locale.ROOT);
                if(command.startsWith("EHLO")||command.startsWith("HELO"))output.print("250 owned-mailbox\r\n");
                else if(command.startsWith("DATA")){
                    if(rejectMail){output.print("451 fixture unavailable\r\n");output.flush();continue;}
                    output.print("354 End with dot\r\n");output.flush();StringBuilder message=new StringBuilder();
                    while((line=input.readLine())!=null&&!line.equals("."))message.append(line.startsWith("..")?line.substring(1):line).append("\r\n");
                    inbox.add(message.toString());output.print("250 accepted by owned mailbox\r\n");
                }else if(command.startsWith("QUIT")){output.print("221 bye\r\n");output.flush();break;}
                else output.print("250 ok\r\n");output.flush();
            }
        }catch(IOException ignored){/* Closing the owned fixture ends the loop. */}});
        properties.add("account-mail.enabled",()->true);properties.add("account-mail.from",()->"security@pathwise.example.test");
        properties.add("account-mail.public-origin",()->webOrigin);properties.add("app.cors.allowed-origins",()->"http://localhost:5173,"+webOrigin);
        properties.add("account-mail.encryption-key",()->Base64.getEncoder().encodeToString(new byte[32]));
        properties.add("account-mail.smtp-host",()->"127.0.0.1");properties.add("account-mail.smtp-port",()->smtp.getLocalPort());
        properties.add("account-mail.starttls",()->false);properties.add("account-mail.initial-delay-ms",()->604800000);
        properties.add("notifications.initial-delay-ms",()->604800000);
    }
    @AfterAll static void close()throws Exception{smtp.close();server.shutdownNow();website.stop(0);}
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired AccountMailService mail;
    @Autowired UserRepository users;@Autowired AccountActionTokenRepository tokens;@Autowired OutboundEmailRepository emails;
    @Autowired NotificationService notifications;@Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @Autowired JobRepository jobs;
    private String email,ip,access;
    @BeforeEach void account()throws Exception{
        NativeNotificationTables.create(db);
        emails.deleteAllInBatch();
        apiPort=port;rejectMail=false;inbox.clear();email="recovery-"+UUID.randomUUID()+"@example.test";ip="fixture-"+UUID.randomUUID();
        access=grant("/auth/register",Map.of("email",email,"password","Original-Fixture-Password1","name","Mailbox fixture"),200).path("accessToken").asText();
    }
    private com.fasterxml.jackson.databind.JsonNode grant(String path,Object body,int status)throws Exception{
        var request=post("/api/v1"+path).contentType("application/json").header("Origin","http://localhost:5173").with(r->{r.setRemoteAddr(ip);return r;}).content(json.writeValueAsString(body));
        if(access!=null)request.header("Authorization","Bearer "+access);
        var response=mvc.perform(request).andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
        return response.isBlank()?json.createObjectNode():json.readTree(response);
    }
    private String link(String action)throws Exception{
        return receivedLink(action).token();
    }

    private record AccountLink(String token,String html) {}

    private AccountLink receivedLink(String action)throws Exception{
        for(int i=0;i<25;i++){
            assertThat(mail.deliverOne()).isTrue();String raw=inbox.poll(5,TimeUnit.SECONDS);if(raw==null)continue;
            var mime=new MimeMessage(jakarta.mail.Session.getInstance(new Properties()),new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
            if(!mime.getAllRecipients()[0].toString().equals(email))continue;
            String text = mailPart(mime,"text/plain");
            assertThat(text).isNotNull();
            var matcher=Pattern.compile("/#account/"+action+"/([A-Za-z0-9_-]{43})").matcher(text);
            if(matcher.find()) {
                String token = matcher.group(1);
                String destination = webOrigin+matcher.group();
                assertThat(mime.getSubject()).isEqualTo(action.equals("reset-password")?RESET_SUBJECT:VERIFICATION_SUBJECT);
                return new AccountLink(token,assertBrandedMail(mime,destination));
            }
        }
        throw new AssertionError("The owned mailbox did not receive this account action.");
    }

    private static String mailPart(jakarta.mail.Part part, String mimeType) throws Exception {
        if (part.isMimeType(mimeType)) return (String) part.getContent();
        if (part.isMimeType("multipart/*")) {
            var multipart = (jakarta.mail.Multipart) part.getContent();
            for (int i=0;i<multipart.getCount();i++) {
                String content = mailPart(multipart.getBodyPart(i), mimeType);
                if (content != null) return content;
            }
        }
        return null;
    }

    private static String assertBrandedMail(MimeMessage mime, String destination) throws Exception {
        var from = (jakarta.mail.internet.InternetAddress) mime.getFrom()[0];
        assertThat(from.getPersonal()).isEqualTo("Pathwise");
        assertThat(mailPart(mime,"text/plain")).contains(destination);
        String html = mailPart(mime,"text/html");
        assertThat(html).contains("<h1",">Pathwise</div>","href=\""+destination+"\"")
            .doesNotContain("<script","<img");
        return html;
    }
    private void privateStatus(String token,int status)throws Exception{mvc.perform(get("/api/v1/account/security").header("Authorization","Bearer "+token)).andExpect(status().is(status));}

    private ResultActions securityStatus() throws Exception {
        return mvc.perform(get("/api/v1/account/security").header("Authorization","Bearer "+access))
            .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"));
    }

    @Test void optedInDigestsUseAllFiltersDeduplicateRemindersAndUnsubscribeWithoutAuthentication()throws Exception{
        var owner=users.findByEmail(email).orElseThrow();
        mvc.perform(put("/api/v1/notifications/preferences").header("Authorization","Bearer "+access).contentType("application/json").content("{\"frequency\":\"DAILY\",\"reminders\":true,\"timeZone\":\"UTC\"}")).andExpect(status().isUnprocessableEntity());
        owner.setEmailVerifiedAt(Instant.now());users.saveAndFlush(owner);String company="Mail fixture "+UUID.randomUUID();
        String filter=json.writeValueAsString(Map.of("keyword","Accountant","location","India","company",company,"skill","Excel","remote",true,"employmentType","FULL_TIME","postedWithinDays",7,"source","manual","arrangement","HYBRID","pay","DISCLOSED"));
        grant("/workspace/items",Map.of("kind","SAVED_SEARCH","title","Finance roles","content",filter),200);
        grant("/workspace/items",Map.of("kind","REMINDER","title","Owned follow-up reminder","content","Private reminder body","dueDate",java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()),200);
        mvc.perform(put("/api/v1/notifications/preferences").header("Authorization","Bearer "+access).contentType("application/json").content("{\"frequency\":\"DAILY\",\"reminders\":true,\"timeZone\":\"UTC\"}")).andExpect(status().isOk());
        for(boolean paid:new boolean[]{true,false}){
            var job=com.jobassistant.entity.Job.builder().title(paid?"Accountant eligible":"Accountant excluded without pay").company(company).location("India").source("manual").sourceJobId(UUID.randomUUID().toString()).employmentType("FULL_TIME").remoteStatus(com.jobassistant.enums.RemoteStatus.HYBRID).salaryDisplay(paid?"INR 8–10 LPA":null).publicationBasis("PUBLISHED").publishedAt(Instant.now()).postedDate(java.time.LocalDate.now(java.time.ZoneOffset.UTC)).applicationUrl("https://example.com/careers/accountant").build();
            job.getJobSkills().add(com.jobassistant.entity.JobSkill.builder().job(job).skill_name("Excel").build());jobs.saveAndFlush(job);
        }
        notifications.process(owner.getId());var queued=emails.findAll().stream().filter(item->item.getUser().getId().equals(owner.getId())&&item.getDeduplicationKey().startsWith("notification:")).toList();assertThat(queued).hasSize(1);assertThat(queued.getFirst().getEncryptedBody()).doesNotContain(company,"Accountant",email);
        db.update("update notification_preferences set next_run_at=?,next_search_at=? where user_id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(10)),java.sql.Timestamp.from(Instant.now().minusSeconds(10)),owner.getId());notifications.process(owner.getId());assertThat(db.queryForObject("select count(*) from outbound_emails where user_id=? and deduplication_key like 'notification:%'",Integer.class,owner.getId())).isEqualTo(1);
        String body=null;for(int i=0;i<25&&body==null;i++){assertThat(mail.deliverOne()).isTrue();String raw=inbox.poll(5,TimeUnit.SECONDS);if(raw==null)continue;var mime=new MimeMessage(jakarta.mail.Session.getInstance(new Properties()),new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));if(mime.getAllRecipients()[0].toString().equals(email)&&mime.getSubject().contains("opportunities"))body=(String)mime.getContent();}
        assertThat(body).contains("Accountant eligible","INR 8–10 LPA","Owned follow-up reminder","New in Pathwise").doesNotContain("Accountant excluded without pay","Private reminder body");
        var matcher=Pattern.compile("/#account/unsubscribe/([0-9]+\\.[A-Za-z0-9_-]+)").matcher(body);assertThat(matcher.find()).isTrue();String unsubscribe=matcher.group(1);
        mail.enqueue(owner,"Pending owned digest","Private pending digest","notification:"+UUID.randomUUID(),Instant.now().plusSeconds(3600));
        var other=users.saveAndFlush(com.jobassistant.entity.User.builder().email("other-notification-"+UUID.randomUUID()+"@example.test").passwordHash("fixture").build());mail.enqueue(other,"Other digest","Other private content","notification:"+UUID.randomUUID(),Instant.now().plusSeconds(3600));
        mvc.perform(post("/api/v1/notifications/unsubscribe").contentType("application/json").content(json.writeValueAsString(Map.of("token",unsubscribe+"invalid")))).andExpect(status().isBadRequest());
        if(Boolean.getBoolean("application.ui.integration"))try(var playwright=com.microsoft.playwright.Playwright.create();var browser=playwright.chromium().launch(new com.microsoft.playwright.BrowserType.LaunchOptions().setHeadless(true))){var page=browser.newPage();page.navigate(webOrigin+"/#account/unsubscribe/"+unsubscribe);var button=page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Stop notification emails").setExact(true));com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(button).isVisible();assertThat(db.queryForObject("select frequency from notification_preferences where user_id=?",String.class,owner.getId())).isEqualTo("DAILY");button.click();com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.STATUS)).containsText("Email notifications are off");page.screenshot(new com.microsoft.playwright.Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target/notifications-unsubscribe.png")));}
        mvc.perform(post("/api/v1/notifications/unsubscribe").contentType("application/json").content(json.writeValueAsString(Map.of("token",unsubscribe)))).andExpect(status().isOk());
        assertThat(db.queryForObject("select frequency from notification_preferences where user_id=?",String.class,owner.getId())).isEqualTo("OFF");assertThat(jobs.findAll().stream().anyMatch(job->company.equals(job.getCompany()))).isTrue();
        assertThat(db.queryForObject("select count(*) from outbound_emails where user_id=? and state='PENDING'",Integer.class,owner.getId())).isZero();assertThat(db.queryForObject("select count(*) from outbound_emails where user_id=? and state='PENDING'",Integer.class,other.getId())).isEqualTo(1);
        notifications.unsubscribe(mail.notificationUnsubscribeToken(other.getId()));
    }

    @Test void resetUsesPrivateSingleUseLinkAndRevokesEverySession()throws Exception{
        var second=grant("/auth/login",Map.of("email",email,"password","Original-Fixture-Password1"),200).path("accessToken").asText();
        var known=grant("/auth/password/forgot",Map.of("email",email.toUpperCase(Locale.ROOT)),200);
        var unknown=grant("/auth/password/forgot",Map.of("email","missing-"+UUID.randomUUID()+"@example.test"),200);assertThat(known).isEqualTo(unknown);
        var queued=emails.findAll().stream().filter(m->m.getSubject().equals(RESET_SUBJECT)).findFirst().orElseThrow();
        assertThat(queued.getEncryptedBody()).doesNotContain("reset-password",email,"localhost");
        String raw=link("reset-password");grant("/auth/email/verify",Map.of("token",raw),400);
        grant("/auth/password/reset",Map.of("token",raw,"password","Replacement-Fixture-Password2"),200);
        privateStatus(access,401);privateStatus(second,401);grant("/auth/password/reset",Map.of("token",raw,"password","Another-Fixture-Password3"),400);
        grant("/auth/login",Map.of("email",email,"password","Original-Fixture-Password1"),401);
        assertThat(grant("/auth/login",Map.of("email",email,"password","Replacement-Fixture-Password2"),200).path("accessToken").asText()).isNotBlank();
        assertThat(emails.findById(queued.getId()).orElseThrow().getEncryptedBody()).isNull();
    }
    @Test void verificationIsExplicitOwnerBoundAndExpires()throws Exception{
        securityStatus().andExpect(jsonPath("$.verificationDelivery").value("QUEUED"));
        grant("/account/email/verification",Map.of(),429);
        var owner=users.findByEmail(email).orElseThrow();assertThat(tokens.findAll().stream().filter(t->t.getUser().getId().equals(owner.getId()))).hasSize(1);
        String raw=link("verify-email");assertThat(users.findById(owner.getId()).orElseThrow().getEmailVerifiedAt()).isNull();
        securityStatus().andExpect(jsonPath("$.verificationDelivery").value("SENT"));
        db.update("update account_action_tokens set created_at=? where user_id=? and purpose='VERIFY_EMAIL'",
            java.sql.Timestamp.from(Instant.now().minusSeconds(61)),owner.getId());
        assertThat(grant("/account/email/verification",Map.of(),200).path("verificationDelivery").asText()).isEqualTo("QUEUED");
        String replacement=link("verify-email");
        grant("/auth/email/verify",Map.of("token",raw),200);assertThat(users.findById(owner.getId()).orElseThrow().getEmailVerifiedAt()).isNotNull();
        grant("/auth/email/verify",Map.of("token",raw),400);
        grant("/auth/email/verify",Map.of("token",replacement),400);
        securityStatus().andExpect(jsonPath("$.verified").value(true))
            .andExpect(jsonPath("$.verificationDelivery").value("NONE"));
        assertThat(grant("/account/email/verification",Map.of(),200).path("verified").asBoolean()).isTrue();
        assertThat(tokens.countByUserIdAndPurposeAndCreatedAtAfter(owner.getId(),"VERIFY_EMAIL",Instant.now().minusSeconds(86400))).isEqualTo(2);
        grant("/auth/password/forgot",Map.of("email",email),200);String reset=link("reset-password");
        for(var token:tokens.findAll())if(token.getUser().getId().equals(owner.getId())&&token.getPurpose().equals("RESET_PASSWORD")){token.setExpiresAt(Instant.now().minusSeconds(1));tokens.saveAndFlush(token);}
        grant("/auth/password/reset",Map.of("token",reset,"password","Replacement-Fixture-Password2"),400);privateStatus(access,200);
    }
    @Test void smtpFailureRemainsPendingAndRetryDeliversWithoutExposingBody()throws Exception{
        link("verify-email");
        grant("/auth/password/forgot",Map.of("email",email),200);rejectMail=true;assertThat(mail.deliverOne()).isTrue();
        var queued=emails.findAll().stream().filter(m->m.getSubject().equals(RESET_SUBJECT)).findFirst().orElseThrow();
        assertThat(queued.getState()).isEqualTo("PENDING");assertThat(queued.getAttempts()).isEqualTo(1);assertThat(inbox).isEmpty();
        queued.setNextAttemptAt(Instant.now().minusSeconds(1));emails.saveAndFlush(queued);rejectMail=false;
        link("reset-password");assertThat(emails.findById(queued.getId()).orElseThrow().getState()).isEqualTo("SENT");
    }
    @Test void concurrentResetCanSucceedOnlyOnce()throws Exception{
        grant("/auth/password/forgot",Map.of("email",email),200);String raw=link("reset-password");var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)){
            var request=(Callable<Integer>)()->{start.await();return mvc.perform(post("/api/v1/auth/password/reset").contentType("application/json").content(json.writeValueAsString(Map.of("token",raw,"password","Concurrent-Fixture-Password2")))).andReturn().getResponse().getStatus();};
            var first=pool.submit(request);var second=pool.submit(request);start.countDown();assertThat(List.of(first.get(10,TimeUnit.SECONDS),second.get(10,TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,400);
        }
    }
    @Test void changingPasswordRequiresCurrentPasswordAndRevokesSessions()throws Exception{
        grant("/account/password",Map.of("currentPassword","incorrect","password","Changed-Fixture-Password2"),400);privateStatus(access,200);
        grant("/account/password",Map.of("currentPassword","Original-Fixture-Password1","password","Changed-Fixture-Password2"),200);privateStatus(access,401);
    }
    @Test void recoveryHasASharedFiveRequestsPerDayBoundWithGenericResponses()throws Exception{
        var owner=users.findByEmail(email).orElseThrow();
        for(int i=0;i<7;i++){
            for(var token:tokens.findAll())if(token.getUser().getId().equals(owner.getId())){token.setCreatedAt(Instant.now().minusSeconds(120));tokens.saveAndFlush(token);}
            grant("/auth/password/forgot",Map.of("email",email),200);
        }
        assertThat(tokens.countByUserIdAndPurposeAndCreatedAtAfter(owner.getId(),"RESET_PASSWORD",Instant.now().minusSeconds(86400))).isEqualTo(5);
        assertThat(emails.findAll().stream().filter(m->m.getSubject().equals(RESET_SUBJECT)&&m.getState().equals("PENDING"))).hasSize(1);
    }
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Asia/Kolkata", "Invalid/TimeZone"})
    void registrationSendsVerificationAndOnlySuccessfulSignInsSendSecurityEmail(String timeZone) throws Exception {
        assertThat(emails.findAll()).extracting(com.jobassistant.entity.OutboundEmail::getSubject)
            .containsExactly(VERIFICATION_SUBJECT);
        String verification = link("verify-email");
        var owner = users.findByEmail(email).orElseThrow();
        var token = tokens.findAll().stream().filter(t -> t.getUser().getId().equals(owner.getId())).findFirst().orElseThrow();
        token.setCreatedAt(Instant.now().minusSeconds(120));
        tokens.saveAndFlush(token);
        var credentials = Map.of("email",email,"password","Original-Fixture-Password1");
        grant("/auth/login",credentials,200);
        assertThat(emails.count()).isEqualTo(1);
        grant("/auth/email/verify",Map.of("token",verification),200);
        grant("/auth/login",Map.of("email",email,"password","Wrong-Fixture-Password1"),401);
        assertThat(emails.count()).isEqualTo(1);
        var signInRequest = new HashMap<>(credentials);
        if (timeZone != null) signInRequest.put("timeZone", timeZone);
        Instant signInStarted = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        var login = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                .with(r->{r.setRemoteAddr(ip);return r;}).content(json.writeValueAsString(signInRequest)))
            .andExpect(status().isOk()).andReturn().getResponse();
        Instant signInFinished = Instant.now();
        String cookie = login.getHeader("Set-Cookie");
        assertThat(cookie).startsWith("pathwise_refresh=");
        var refresh = new jakarta.servlet.http.Cookie("pathwise_refresh",cookie.substring("pathwise_refresh=".length(),cookie.indexOf(';')));
        mvc.perform(post("/api/v1/auth/refresh").header("Origin","http://localhost:5173").cookie(refresh)
                .contentType("application/json").content("{}"))
            .andExpect(status().isOk());
        assertThat(emails.findAll()).extracting(com.jobassistant.entity.OutboundEmail::getSubject)
            .containsExactlyInAnyOrder(VERIFICATION_SUBJECT, "New sign-in to Pathwise");
        assertThat(mail.deliverOne()).isTrue();
        String raw = inbox.poll(5,TimeUnit.SECONDS);
        assertThat(raw).isNotNull();
        var notice = new MimeMessage(jakarta.mail.Session.getInstance(new Properties()),
            new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
        assertThat(notice.getAllRecipients()[0].toString()).isEqualTo(email);
        assertThat(notice.getSubject()).isEqualTo("New sign-in to Pathwise");
        String html = assertBrandedMail(notice,webOrigin+"/#account/forgot");
        String plain = mailPart(notice,"text/plain");
        assertThat(plain).contains("successful sign-in",webOrigin+"/#account/forgot")
            .doesNotContain(refresh.getValue(),verification);
        var timestamp = Pattern.compile("at (\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2})").matcher(plain);
        assertThat(timestamp.find()).isTrue();
        boolean inIndia = "Asia/Kolkata".equals(timeZone);
        String formatted = timestamp.group(1) + (inIndia ? " (UTC+05:30)" : " UTC");
        assertThat(plain).contains(formatted + ".");
        assertThat(html).contains(formatted + ".");
        ZoneId displayZone = inIndia ? ZoneId.of("Asia/Kolkata") : ZoneOffset.UTC;
        assertThat(LocalDateTime.parse(timestamp.group(1), DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT))
            .atZone(displayZone).toInstant()).isBetween(signInStarted, signInFinished);
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="application.ui.integration",matches="true")
    void actualBrowserAndMailboxCompleteRecoveryAndVerification()throws Exception{
        AccountLink verification=receivedLink("verify-email");
        try(var playwright=com.microsoft.playwright.Playwright.create();
            var browser=playwright.chromium().launch(new com.microsoft.playwright.BrowserType.LaunchOptions().setHeadless(true));
            var context=browser.newContext(new com.microsoft.playwright.Browser.NewContextOptions().setTimezoneId("Asia/Kolkata"));
            var page=context.newPage()){
            page.navigate(webOrigin+"/#account/forgot");page.getByLabel("Email address").fill(email);page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Send reset link").setExact(true)).click();
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.STATUS)).containsText("If an account exists");
            AccountLink reset=receivedLink("reset-password");
            page.navigate("about:blank");
            page.setViewportSize(900,600);
            page.setContent(reset.html());
            var resetButton=page.getByRole(com.microsoft.playwright.options.AriaRole.LINK,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Reset password").setExact(true));
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(resetButton).isVisible();
            page.screenshot(new com.microsoft.playwright.Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target/pathwise-reset-email-desktop.png")));
            page.setViewportSize(390,590);
            assertThat((Boolean)page.evaluate("document.documentElement.scrollWidth === innerWidth")).isTrue();
            page.screenshot(new com.microsoft.playwright.Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target/pathwise-reset-email-mobile.png")));
            resetButton.click();
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page).hasURL(webOrigin+"/#account/reset-password");
            page.getByLabel("New password",new com.microsoft.playwright.Page.GetByLabelOptions().setExact(true)).fill("Browser-Fixture-Password2");page.getByLabel("Confirm new password").fill("Browser-Fixture-Password2");
            page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Update password").setExact(true)).click();
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.STATUS)).containsText("Password updated");privateStatus(access,401);
            var settings=context.newPage();
            settings.setViewportSize(1300,900);
            settings.navigate(webOrigin+"/#Discover%20jobs");
            settings.getByRole(com.microsoft.playwright.options.AriaRole.NAVIGATION,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Main navigation"))
                .getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,new com.microsoft.playwright.Locator.GetByRoleOptions().setName("Settings").setExact(true)).click();
            var signIn=settings.getByRole(com.microsoft.playwright.options.AriaRole.DIALOG,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Welcome back"));
            signIn.getByLabel("Email address").fill(email);
            signIn.getByLabel("Password",new com.microsoft.playwright.Locator.GetByLabelOptions().setExact(true)).fill("Browser-Fixture-Password2");
            var loginRequest = settings.waitForRequest(request -> request.url().endsWith("/api/v1/auth/login"),
                () -> signIn.locator("button[type=submit], .auth-submit").click());
            assertThat(json.readTree(loginRequest.postData()).path("timeZone").asText()).isIn("Asia/Kolkata", "Asia/Calcutta");
            var emailSection=settings.getByRole(com.microsoft.playwright.options.AriaRole.REGION,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Email verification").setExact(true));
            var passwordSection=settings.getByRole(com.microsoft.playwright.options.AriaRole.REGION,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Password").setExact(true));
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(emailSection).containsText("Verification needed");
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(emailSection).containsText("Verify your Pathwise email address");
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(passwordSection.getByText("Change password")).isVisible();
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(emailSection.getByText("Change password")).hasCount(0);
            settings.screenshot(new com.microsoft.playwright.Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target/account-settings-verification-desktop.png")));
            page.navigate("about:blank");
            page.setContent(verification.html());
            page.getByRole(com.microsoft.playwright.options.AriaRole.LINK,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Verify email address").setExact(true)).click();
            assertThat(users.findByEmail(email).orElseThrow().getEmailVerifiedAt()).isNull();
            page.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Verify email address").setExact(true)).click();
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.STATUS)).containsText("Email address verified");
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(page.getByRole(com.microsoft.playwright.options.AriaRole.LINK,new com.microsoft.playwright.Page.GetByRoleOptions().setName("Go to account settings").setExact(true))).hasAttribute("href","#Settings");
            page.setViewportSize(390,844);page.screenshot(new com.microsoft.playwright.Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target/account-verification-mobile.png")).setFullPage(true));
            settings.bringToFront();
            settings.evaluate("window.dispatchEvent(new Event('focus'))");
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(emailSection).containsText("Verification is complete.");
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(emailSection.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON)).hasCount(0);
            settings.setViewportSize(390,844);
            settings.reload();
            com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat(emailSection).containsText("Verification is complete.");
            assertThat((Boolean)settings.evaluate("document.documentElement.scrollWidth === innerWidth")).isTrue();
            settings.screenshot(new com.microsoft.playwright.Page.ScreenshotOptions().setPath(java.nio.file.Path.of("target/account-settings-verification-mobile.png")));
        }
    }
}
