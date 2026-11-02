package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class ResumeRemoteExportIntegrationTest {
    @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired JdbcTemplate db;
    @MockBean ResumePdfWorkerClient worker;
    private String owner,other;
    @BeforeEach void setup()throws Exception{owner=register();other=register();when(worker.configured()).thenReturn(true);}
    private String register()throws Exception{return json.readTree(mvc.perform(post("/api/v1/auth/register").with(r->{r.setRemoteAddr(UUID.randomUUID().toString());return r;}).contentType("application/json").content(json.writeValueAsBytes(Map.of("name","Worker fixture","email",UUID.randomUUID()+"@example.test","password","Remote-Export-Fixture1")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();}
    private JsonNode approved()throws Exception{
        String source=LatexTemplateTest.fixture(),text=LatexTemplate.extract(source);
        var resume=json.readTree(mvc.perform(post("/api/v1/resumes").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("title","Original template","content",text,"format","LATEX","latexSource",source)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var version=json.readTree(mvc.perform(post("/api/v1/workspace/items").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("kind","RESUME_VERSION","title","Reviewed template","resumeId",resume.get("id").asLong(),"content",text,"expectedOriginalContent",text)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        return json.readTree(mvc.perform(post("/api/v1/workspace/items/"+version.get("id").asLong()+"/approve").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("content",text,"revision",version.get("revision").asLong())))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    @Test void onlyTheReviewedOwnerCanSendASavedSnapshotToTheWorker()throws Exception{
        var saved=approved();String path="/api/v1/resume-studio/versions/"+saved.get("id").asLong()+"/pdf";
        mvc.perform(get(path).param("revision",saved.get("revision").asText()).header("Authorization","Bearer "+other)).andExpect(status().isNotFound());
        mvc.perform(get(path).param("revision","999").header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
        verify(worker,never()).export(anyString(),anyString(),anyString());
        when(worker.export(anyString(),anyString(),anyString())).thenReturn(new ResumePdfService.CheckedPdf("%PDF-owned-fixture".getBytes(),1,"Reviewed text"));
        mvc.perform(get(path).param("revision",saved.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(header().string("X-PDF-Pages","1"));
    }
    @Test void reviewRevokedDuringRemoteCompilationCannotReturnAStalePdf()throws Exception{
        var saved=approved();long id=saved.get("id").asLong();
        when(worker.export(anyString(),anyString(),anyString())).thenAnswer(call->{db.update("update workspace_items set reviewed=false,revision=revision+1 where id=?",id);return new ResumePdfService.CheckedPdf("%PDF-owned-fixture".getBytes(),1,"Reviewed text");});
        mvc.perform(get("/api/v1/resume-studio/versions/"+id+"/pdf").param("revision",saved.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
    }
    @Test void unavailableWorkerDoesNotChangeOrUnapproveTheSavedVersion()throws Exception{
        var saved=approved();long id=saved.get("id").asLong();var before=db.queryForMap("select revision,reviewed,content,latex_source from workspace_items where id=?",id);
        when(worker.export(anyString(),anyString(),anyString())).thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"The isolated PDF worker is temporarily unavailable."));
        mvc.perform(get("/api/v1/resume-studio/versions/"+id+"/pdf").param("revision",saved.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isServiceUnavailable());
        assertThat(db.queryForMap("select revision,reviewed,content,latex_source from workspace_items where id=?",id)).isEqualTo(before);
    }
}
