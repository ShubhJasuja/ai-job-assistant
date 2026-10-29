package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class ResumeDesignIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @org.springframework.boot.test.mock.mockito.SpyBean ResumeDocumentRenderer renderer;
    private String owner,other;
    @BeforeEach void accounts()throws Exception{owner=register();other=register();}
    private String register()throws Exception{
        var response=mvc.perform(post("/api/v1/auth/register").with(r->{r.setRemoteAddr(UUID.randomUUID().toString());return r;}).contentType("application/json").content(json.writeValueAsString(Map.of("name","Asha Rao","email",UUID.randomUUID()+"@example.test","password","Resume-Design-Fixture1")))).andExpect(status().isOk()).andReturn();
        return json.readTree(response.getResponse().getContentAsString()).get("accessToken").asText();
    }
    private ResumeDesign design(String name){return new ResumeDesign("MODERN",name,"Operations coordinator","Pune, India",List.of(new ResumeDesign.Section("Experience","- Prepared supplier reports.\n- Reconciled invoices.")));}
    private Map<String,Object> request(String name,long revision){return Map.of("title","My structured resume","content","Client content is not authoritative","format","TEXT","design",design(name),"revision",revision);}
    private JsonNode create()throws Exception{return json.readTree(mvc.perform(post("/api/v1/resumes").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(request("Asha Rao",0)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    @Test void structuredContentIsCanonicalAndUpdatesAreRevisionAndOwnerBound()throws Exception{
        var resume=create();long id=resume.get("id").asLong(),revision=resume.get("revision").asLong();
        assertThat(resume.get("content").asText()).isEqualTo(design("Asha Rao").text());assertThat(resume.at("/design/template").asText()).isEqualTo("MODERN");
        mvc.perform(get("/api/v1/resumes/"+id+"/document/pdf").param("revision",String.valueOf(revision)).header("Authorization","Bearer "+other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/resumes/"+id+"/document/pdf").param("revision","99").header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
        mvc.perform(put("/api/v1/resumes/"+id).header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(request("Asha Updated",revision)))).andExpect(status().isOk());
        mvc.perform(put("/api/v1/resumes/"+id).header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(request("Stale overwrite",revision)))).andExpect(status().isConflict());
    }
    @Test void reviewedVersionsKeepDesignAndContentSnapshotsAfterOriginalChanges()throws Exception{
        var resume=create();long id=resume.get("id").asLong();String text=resume.get("content").asText();
        var version=json.readTree(mvc.perform(post("/api/v1/workspace/items").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(Map.of("kind","RESUME_VERSION","title","Reviewed supplier role","resumeId",id,"content",text,"expectedOriginalContent",text)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String root="/api/v1/resume-studio/versions/"+version.get("id").asLong();String revision=version.get("revision").asText();
        mvc.perform(get(root+"/pdf").param("revision",revision).header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
        version=json.readTree(mvc.perform(post("/api/v1/workspace/items/"+version.get("id").asLong()+"/approve").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(Map.of("content",text,"revision",version.get("revision").asLong())))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        revision=version.get("revision").asText();
        mvc.perform(put("/api/v1/resumes/"+id).header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(request("A different original name",resume.get("revision").asLong())))).andExpect(status().isOk());
        var output=mvc.perform(get(root+"/pdf").param("revision",revision).header("Authorization","Bearer "+owner)).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andReturn().getResponse().getContentAsByteArray();
        try(var pdf=org.apache.pdfbox.Loader.loadPDF(output)){assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf)).contains("Asha Rao").doesNotContain("different original");}
        mvc.perform(get(root+"/docx").param("revision",revision).header("Authorization","Bearer "+owner)).andExpect(status().isOk()).andExpect(content().contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        mvc.perform(get(root+"/pdf").param("revision",revision).header("Authorization","Bearer "+other)).andExpect(status().isNotFound());
    }
    @Test void plainTextUpdatesClearAnObsoleteDesignAndExportsRemainAvailable()throws Exception{
        var resume=create();long id=resume.get("id").asLong();
        var changed=json.readTree(mvc.perform(put("/api/v1/resumes/"+id).header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(Map.of("title","Text edited","content","Asha\nNew reviewed text","revision",resume.get("revision").asLong())))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(changed.get("design").isNull()).isTrue();
        mvc.perform(get("/api/v1/resumes/"+id+"/document/docx").param("revision",changed.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isOk());
    }
    @Test void invalidStructuresAndAnonymousExportAreRejected()throws Exception{
        mvc.perform(post("/api/v1/resumes").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsString(request("",0)))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/resumes/1/document/pdf").param("revision","0")).andExpect(status().isUnauthorized());
    }
    @Test void changingAnOriginalDuringRenderingRejectsItsStaleExport()throws Exception{
        var resume=create();long id=resume.get("id").asLong();
        org.mockito.Mockito.doAnswer(call->{db.update("update resumes set revision=revision+1 where id=?",id);return call.callRealMethod();}).when(renderer).pdf(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any());
        mvc.perform(get("/api/v1/resumes/"+id+"/document/pdf").param("revision",resume.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
    }
    @Test void revokingReviewDuringRenderingRejectsTheVersionExport()throws Exception{
        var resume=create();String text=resume.get("content").asText();
        var version=json.readTree(mvc.perform(post("/api/v1/workspace/items").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("kind","RESUME_VERSION","title","Reviewed version","resumeId",resume.get("id").asLong(),"content",text,"expectedOriginalContent",text)))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        long id=version.get("id").asLong();
        version=json.readTree(mvc.perform(post("/api/v1/workspace/items/"+id+"/approve").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("content",text,"revision",version.get("revision").asLong())))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        org.mockito.Mockito.doAnswer(call->{db.update("update workspace_items set reviewed=false,revision=revision+1 where id=?",id);return call.callRealMethod();}).when(renderer).pdf(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.any());
        mvc.perform(get("/api/v1/resume-studio/versions/"+id+"/pdf").param("revision",version.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
    }
}
