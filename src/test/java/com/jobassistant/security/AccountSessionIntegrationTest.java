package com.jobassistant.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.repository.*;
import com.jobassistant.service.AuthSessionService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
@TestPropertySource(properties="auth.cookie-secure=true")
class AccountSessionIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired UserRepository users;
    @Autowired AuthSessionRepository sessions;@Autowired AuthRefreshTokenRepository tokens;
    @Autowired AuthSessionService service;@Autowired JwtService jwt;
    private String email,ip;
    private static final java.util.concurrent.atomic.AtomicInteger clients=new java.util.concurrent.atomic.AtomicInteger();
    @BeforeEach void identity(){email="account-"+UUID.randomUUID()+"@example.test";ip="192.0.2."+clients.incrementAndGet();}
    private MockHttpServletRequestBuilder req(MockHttpServletRequestBuilder request){return request.with(r->{r.setRemoteAddr(ip);return r;}).header("Origin","http://localhost:5173").contentType("application/json");}
    private MvcResult register()throws Exception{return mvc.perform(req(post("/api/v1/auth/register")).content(json.writeValueAsString(Map.of("email",email,"password","Secure-Fixture-Password1","name","Account fixture")))).andExpect(status().isOk()).andReturn();}
    private MvcResult login()throws Exception{return mvc.perform(req(post("/api/v1/auth/login")).content(json.writeValueAsString(Map.of("email",email.toUpperCase(Locale.ROOT),"password","Secure-Fixture-Password1")))).andExpect(status().isOk()).andReturn();}
    private String access(MvcResult result)throws Exception{return json.readTree(result.getResponse().getContentAsString()).path("accessToken").asText();}
    private Cookie cookie(MvcResult result){String header=result.getResponse().getHeader("Set-Cookie");return new Cookie("pathwise_refresh",header.substring("pathwise_refresh=".length(),header.indexOf(';')));}
    private MvcResult refresh(Cookie cookie,int status)throws Exception{return mvc.perform(req(post("/api/v1/auth/refresh")).cookie(cookie).content("{}")).andExpect(status().is(status)).andReturn();}
    private void profile(String token,int status)throws Exception{mvc.perform(req(get("/api/v1/profile")).header("Authorization","Bearer "+token)).andExpect(status().is(status));}

    @Test void credentialsAreHttpOnlyAndHashedAndOpaqueTokensCannotAuthenticate()throws Exception{
        var account=register();String raw=cookie(account).getValue();assertThat(raw).hasSize(64);
        assertThat(account.getResponse().getHeader("Set-Cookie")).contains("HttpOnly","Secure","SameSite=Strict","Path=/api/v1/auth");
        assertThat(json.readTree(account.getResponse().getContentAsString()).path("refreshToken").isNull()).isTrue();
        assertThat(tokens.findAll()).noneMatch(t->t.getTokenHash().equals(raw));profile(access(account),200);profile(raw,401);
        assertThat(users.findByEmail(email).orElseThrow().getAuthVersion()).isZero();
    }
    @Test void refreshRotatesAndLogoutRevokesBothOldAndNewAccessTokens()throws Exception{
        var account=register();var renewed=refresh(cookie(account),200);assertThat(cookie(renewed).getValue()).isNotEqualTo(cookie(account).getValue());
        profile(access(renewed),200);
        mvc.perform(req(post("/api/v1/auth/logout")).cookie(cookie(renewed)).content("{}")).andExpect(status().isNoContent());
        profile(access(account),401);profile(access(renewed),401);refresh(cookie(renewed),401);
    }
    @Test void replayRevokesItsFamilyButNotAnotherDevice()throws Exception{
        var first=register();var other=login();var rotated=refresh(cookie(first),200);refresh(cookie(first),401);
        profile(access(rotated),401);profile(access(other),200);
    }
    @Test void logoutAllInvalidatesLegacyAndAllDeviceCredentialsButAllowsNewLogin()throws Exception{
        var first=register();var other=login();var user=users.findByEmail(email).orElseThrow();String legacy=jwt.generateAccessToken(user);profile(legacy,200);
        mvc.perform(req(post("/api/v1/auth/logout-all")).header("Authorization","Bearer "+access(first)).content("{}")).andExpect(status().isNoContent());
        profile(access(first),401);profile(access(other),401);profile(legacy,401);refresh(cookie(other),401);profile(access(login()),200);
    }
    @Test void aForeignOriginCannotConsumeACookieAndResponsesCannotBeCached()throws Exception{
        var first=register();mvc.perform(post("/api/v1/auth/refresh").header("Origin","https://untrusted.example").cookie(cookie(first)).contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(req(post("/api/v1/auth/refresh")).header("Origin","https://untrusted.example").cookie(cookie(first)).content("{}")).andExpect(status().isForbidden());
        var response=refresh(cookie(first),200);assertThat(response.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
        mvc.perform(post("/api/v1/auth/refresh").cookie(cookie(response)).contentType("application/json").content("{}")).andExpect(status().isForbidden());
    }
    @Test void anExpiredSessionCannotRefreshOrAccessPrivateData()throws Exception{
        var first=register();String id=jwt.extractClaim(access(first),c->c.get("sid",String.class));var session=sessions.findById(id).orElseThrow();session.setExpiresAt(java.time.Instant.now().minusSeconds(1));sessions.saveAndFlush(session);
        profile(access(first),401);refresh(cookie(first),401);
    }
    @Test void simultaneousReuseCannotProduceTwoLiveSessionCredentials()throws Exception{
        var first=register();String raw=cookie(first).getValue();var start=new java.util.concurrent.CountDownLatch(1);
        try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)){
            var a=pool.submit(()->{start.await();return service.refresh(raw);});var b=pool.submit(()->{start.await();return service.refresh(raw);});start.countDown();
            var one=a.get(10,java.util.concurrent.TimeUnit.SECONDS);var two=b.get(10,java.util.concurrent.TimeUnit.SECONDS);
            assertThat((one==null?0:1)+(two==null?0:1)).isEqualTo(1);var granted=one==null?two:one;profile(granted.getAccessToken(),401);
        }
    }
    @Test void emailCaseDoesNotCreateASecondAccount()throws Exception{
        register();mvc.perform(req(post("/api/v1/auth/register")).content(json.writeValueAsString(Map.of("email",email.toUpperCase(Locale.ROOT),"password","Secure-Fixture-Password1","name","Duplicate")))).andExpect(status().isConflict());profile(access(login()),200);
    }
    @Test void activeDeviceSessionsAreBoundedWithoutPreventingANewLogin()throws Exception{
        var first=register();var user=users.findByEmail(email).orElseThrow();com.jobassistant.dto.AuthResponse latest=null;
        for(int i=0;i<20;i++)latest=service.issue(user);
        assertThat(sessions.findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtAsc(user.getId(),java.time.Instant.now())).hasSize(20);
        profile(access(first),401);profile(latest.getAccessToken(),200);
    }
    @Test void mixedAccountCookieAndBearerCannotRevokeOrClearTheOtherAccount()throws Exception{
        var first=register();email="other-"+UUID.randomUUID()+"@example.test";var other=register();
        mvc.perform(req(post("/api/v1/auth/logout")).cookie(cookie(other)).header("Authorization","Bearer "+access(first)).content("{}")).andExpect(status().isConflict()).andExpect(header().doesNotExist("Set-Cookie"));
        profile(access(first),200);profile(access(other),200);refresh(cookie(other),200);
    }
    @Test void sameOwnerReloginLogoutRevokesBothPresentedSessionsButNotOtherDevices()throws Exception{
        var first=register();var current=login();var otherDevice=login();
        mvc.perform(req(post("/api/v1/auth/logout")).cookie(cookie(current)).header("Authorization","Bearer "+access(first)).content("{}")).andExpect(status().isNoContent());
        profile(access(first),401);profile(access(current),401);profile(access(otherDevice),200);
    }
}
