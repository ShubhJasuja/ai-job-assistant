package com.jobassistant.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class AccountDataIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired UserRepository users;
    @Autowired ResumeRepository resumes;@Autowired WorkspaceItemRepository items;@Autowired JobRepository jobs;
    @Autowired ApplicationRepository applications;@Autowired ApplicationDraftRepository drafts;
    @Autowired ApplicationExecutionTaskRepository tasks;@Autowired org.springframework.jdbc.core.JdbcTemplate db;
    private String token,email;private User owner,other;private Job shared;
    @BeforeEach void seed()throws Exception{
        NativeNotificationTables.create(db);
        email="privacy-"+UUID.randomUUID()+"@example.test";
        var result=mvc.perform(post("/api/v1/auth/register").contentType("application/json").with(r->{r.setRemoteAddr(UUID.randomUUID().toString());return r;}).content(json.writeValueAsString(Map.of("email",email,"password","Privacy-Fixture-Password1","name","Private fixture")))).andExpect(status().isOk()).andReturn();
        token=json.readTree(result.getResponse().getContentAsString()).path("accessToken").asText();owner=users.findByEmail(email).orElseThrow();
        other=users.saveAndFlush(User.builder().email("other-"+UUID.randomUUID()+"@example.test").passwordHash("not-exportable").build());
        shared=jobs.saveAndFlush(Job.builder().title("Shared role").company("Shared employer").location("India").applicationUrl("https://example.test/apply").source("fixture").sourceJobId(UUID.randomUUID().toString()).build());
        var original=resumes.saveAndFlush(Resume.builder().user(owner).title("Original").content("Private original text").isBase(true).format("LATEX").latexSource("private-latex-source").build());
        resumes.saveAndFlush(Resume.builder().user(owner).title("Derived").content("Private tailored text").isBase(false).baseResume(original).build());
        resumes.saveAndFlush(Resume.builder().user(other).title("Other original").content("Other candidate secret").isBase(true).build());
        var item=new WorkspaceItem();item.setUser(owner);item.setKind(WorkspaceItem.Kind.RESUME_VERSION);item.setTitle("Archived private draft");item.setContent("Private archived text");item.setResume(original);item.setDeletedAt(LocalDateTime.now());items.saveAndFlush(item);
        applications.saveAndFlush(Application.builder().user(owner).job(shared).status(com.jobassistant.enums.ApplicationStatus.APPLIED).build());
    }
    private ResultActions remove(String password,String confirmation)throws Exception{return mvc.perform(post("/api/v1/account/delete").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(Map.of("password",password,"confirmation",confirmation,"userId",other.getId()))));}
    @Test void exportIncludesStoredAndArchivedContentButNoOtherOwnerOrCredentials()throws Exception{
        mvc.perform(get("/api/v1/account/export")).andExpect(status().isUnauthorized());
        var start=mvc.perform(get("/api/v1/account/export").header("Authorization","Bearer "+token)).andExpect(request().asyncStarted()).andReturn();
        var response=mvc.perform(asyncDispatch(start)).andExpect(status().isOk()).andReturn().getResponse();
        Map<String,String> archive=new HashMap<>();try(var zip=new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()),StandardCharsets.UTF_8)){ZipEntry entry;while((entry=zip.getNextEntry())!=null)archive.put(entry.getName(),new String(zip.readAllBytes(),StandardCharsets.UTF_8));}
        assertThat(archive).containsKeys("manifest.json","account.ndjson","resumes.ndjson","workspace_items.ndjson","sessions.ndjson","email_history.ndjson");
        assertThat(archive.get("resumes.ndjson")).contains("Private original text","Private tailored text","private-latex-source");assertThat(archive.get("workspace_items.ndjson")).contains("Private archived text");
        String all=String.join("\n",archive.values());assertThat(all).doesNotContain("Other candidate secret","not-exportable","password_hash","token_hash","encrypted_body");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
    }
    @Test void wrongPasswordOrMissingConfirmationNeverDeletesAnything()throws Exception{
        remove("wrong","DELETE MY ACCOUNT").andExpect(status().isBadRequest());remove("Privacy-Fixture-Password1","DELETE").andExpect(status().isBadRequest());assertThat(users.existsById(owner.getId())).isTrue();
    }
    @Test void deletionIsOwnerScopedDependencySafeAndRevokesAccess()throws Exception{
        remove("Privacy-Fixture-Password1","DELETE MY ACCOUNT").andExpect(status().isNoContent());
        assertThat(users.existsById(owner.getId())).isFalse();assertThat(users.existsById(other.getId())).isTrue();assertThat(jobs.existsById(shared.getId())).isTrue();
        assertThat(db.queryForObject("select count(*) from account_deletion_receipts where former_user_id=?",Integer.class,owner.getId())).isEqualTo(1);
        assertThat(db.queryForObject("select count(*) from resumes where user_id=?",Integer.class,owner.getId())).isZero();
        assertThat(db.queryForObject("select count(*) from workspace_items where user_id=?",Integer.class,owner.getId())).isZero();
        assertThat(db.queryForObject("select count(*) from resumes where user_id=?",Integer.class,other.getId())).isEqualTo(1);
        mvc.perform(get("/api/v1/profile").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
    }
    @Test void unresolvedOrQueuedExecutionPreventsDeletionWithoutDiscardingAudit()throws Exception{
        var draft=drafts.saveAndFlush(ApplicationDraft.builder().user(owner).job(shared).status("UNCERTAIN").build());
        remove("Privacy-Fixture-Password1","DELETE MY ACCOUNT").andExpect(status().isConflict());
        draft.setStatus("PENDING");drafts.saveAndFlush(draft);
        var task=new ApplicationExecutionTask();task.setId(UUID.randomUUID().toString());task.setDraft(draft);task.setPayloadHash("fixture-hash");task.setAction("SUBMIT");task.setStatus("QUEUED");task.setCreatedAt(LocalDateTime.now());task.setLeaseUntil(LocalDateTime.now().plusMinutes(1));tasks.saveAndFlush(task);
        remove("Privacy-Fixture-Password1","DELETE MY ACCOUNT").andExpect(status().isConflict());assertThat(users.existsById(owner.getId())).isTrue();assertThat(tasks.existsById(task.getId())).isTrue();
        task.setStatus("DONE");tasks.saveAndFlush(task);remove("Privacy-Fixture-Password1","DELETE MY ACCOUNT").andExpect(status().isNoContent());
    }
}
