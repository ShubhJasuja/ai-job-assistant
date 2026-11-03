package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.mock.web.MockMultipartFile;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class ResumePdfRetentionIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired org.springframework.jdbc.core.JdbcTemplate db;@Autowired AccountDataService accounts;
    private String owner,other;private byte[] source;
    static final String PASSWORD="Retained-Pdf-Fixture1";
    @BeforeEach void setup()throws Exception{com.jobassistant.security.NativeNotificationTables.create(db);owner=register();other=register();source=pdf();}
    private String register()throws Exception{return body(mvc.perform(post("/api/v1/auth/register").with(r->{r.setRemoteAddr(UUID.randomUUID().toString());return r;}).contentType("application/json").content(json.writeValueAsBytes(Map.of("name","Candidate Example","email",UUID.randomUUID()+"@example.test","password",PASSWORD)))).andExpect(status().isOk())).get("accessToken").asText();}
    private JsonNode body(ResultActions action)throws Exception{return json.readTree(action.andReturn().getResponse().getContentAsString());}
    private static byte[] pdf()throws Exception{
        try(var document=new PDDocument();var output=new ByteArrayOutputStream()){
            var page=new PDPage(PDRectangle.LETTER);document.addPage(page);
            try(var stream=new PDPageContentStream(document,page)){
                stream.beginText();stream.setFont(new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN),9);stream.newLineAtOffset(40,750);
                for(String line:("Candidate Example\nProjects\n"+java.util.stream.IntStream.rangeClosed(1,60).mapToObj(i->"- Built Java reporting tools for team "+i+".").collect(java.util.stream.Collectors.joining("\n"))).split("\n")){stream.showText(line);stream.newLineAtOffset(0,-9.5f);}stream.endText();
            }
            document.save(output);return output.toByteArray();
        }
    }
    private JsonNode upload(String token)throws Exception{return body(mvc.perform(multipart("/api/v1/resumes/import").file(new MockMultipartFile("file","Original.pdf","application/pdf",source)).param("title","Original layout").header("Authorization","Bearer "+token)).andExpect(status().isOk()));}
    private byte[] download(JsonNode resume,String token)throws Exception{return mvc.perform(get("/api/v1/resumes/"+resume.get("id").asLong()+"/document/pdf").param("revision",resume.get("revision").asText()).header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();}
    private JsonNode profile(JsonNode resume)throws Exception{return body(mvc.perform(put("/api/v1/application-profile").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("name","Candidate Example","email","candidate@example.test","phone","9000000000","details",Map.of("given_name","Candidate","family_name","Example"),"skills",List.of("Java"),"defaultResumeId",resume.get("id").asLong(),"defaultResumeRevision",resume.get("revision").asLong(),"confirmed",true)))).andExpect(status().isOk()));}
    private JsonNode packet(JsonNode resume)throws Exception{var profile=profile(resume);return body(mvc.perform(post("/api/v1/browser-autofill/package").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("destination","https://job-boards.greenhouse.io/owned-fixture/jobs/123","profileRevision",profile.get("revision").asLong(),"resumeRevision",resume.get("revision").asLong(),"approved",true)))).andExpect(status().isOk()));}
    @Test void importsAndAutofillKeepExactOriginalBytesFontsPageSizeAndCount()throws Exception{
        var resume=upload(owner);assertThat(resume.get("originalPdfAvailable").asBoolean()).isTrue();assertThat(resume.get("originalPdfPages").asInt()).isEqualTo(1);assertThat(resume.has("bytes")).isFalse();
        assertThat(download(resume,owner)).isEqualTo(source);assertThat(Base64.getDecoder().decode(packet(resume).at("/resume/base64").asText())).isEqualTo(source);
        Files.createDirectories(Path.of("target/resume-pdf-retention"));Files.write(Path.of("target/resume-pdf-retention/retained-original.pdf"),source);
        try(var pdf=org.apache.pdfbox.Loader.loadPDF(source)){assertThat(pdf.getNumberOfPages()).isEqualTo(1);assertThat(pdf.getPage(0).getMediaBox().getWidth()).isEqualTo(612);}
        mvc.perform(get("/api/v1/resumes/"+resume.get("id").asLong()+"/document/pdf").param("revision",resume.get("revision").asText()).header("Authorization","Bearer "+other)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/resumes/"+resume.get("id").asLong()+"/document/pdf").param("revision","999").header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
        mvc.perform(multipart("/api/v1/resumes/import").file(new MockMultipartFile("file","Original.pdf","application/pdf",source))).andExpect(status().isUnauthorized());
    }
    @Test void changedTextNeverAttachesAStalePdfAndReviewedOriginalSnapshotsRemainFaithful()throws Exception{
        var resume=upload(owner);String original=resume.get("content").asText();
        var version=body(mvc.perform(post("/api/v1/workspace/items").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("kind","RESUME_VERSION","title","Reviewed version","resumeId",resume.get("id").asLong(),"content",original+"\n- Tested Java tools.","expectedOriginalContent",original)))).andExpect(status().isOk()));
        version=body(mvc.perform(post("/api/v1/workspace/items/"+version.get("id").asLong()+"/approve").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("content",version.get("content").asText(),"revision",version.get("revision").asLong())))).andExpect(status().isOk()));
        var changed=body(mvc.perform(put("/api/v1/resumes/"+resume.get("id").asLong()).header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("title","Edited source","content",original+"\n- Reviewed supplier records.","revision",resume.get("revision").asLong())))).andExpect(status().isOk()));
        assertThat(changed.get("originalPdfAvailable").asBoolean()).isFalse();byte[] changedBytes=download(changed,owner);assertThat(changedBytes).isNotEqualTo(source);
        try(var pdf=org.apache.pdfbox.Loader.loadPDF(changedBytes)){assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf)).contains("Reviewed supplier records");}
        assertThat(Base64.getDecoder().decode(packet(changed).at("/resume/base64").asText())).isNotEqualTo(source);
        String route="/api/v1/resume-studio/versions/"+version.get("id").asLong()+"/pdf";
        assertThat(mvc.perform(get(route).param("original","true").param("revision",version.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).isEqualTo(source);
        byte[] tailored=mvc.perform(get(route).param("revision",version.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try(var pdf=org.apache.pdfbox.Loader.loadPDF(tailored)){assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf)).contains("Tested Java tools");assertThat(pdf.getNumberOfPages()).isEqualTo(1);}
    }
    @Test void privateExportIncludesOriginalBytesAndAccountDeletionRemovesOnlyOwnedSources()throws Exception{
        var resume=upload(owner);var otherResume=upload(other);Long id=resume.get("id").asLong();Long ownerId=db.queryForObject("select user_id from resumes where id=?",Long.class,id);
        var output=new ByteArrayOutputStream();accounts.export(ownerId,output);JsonNode exported=null;
        try(var zip=new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))){ZipEntry entry;while((entry=zip.getNextEntry())!=null)if(entry.getName().equals("resume_original_pdfs.ndjson"))exported=json.readTree(zip.readAllBytes());}
        assertThat(exported).isNotNull();assertThat(exported.get("resume_id").asLong()).isEqualTo(id);assertThat(exported.get("bytes").binaryValue()).isEqualTo(source);
        mvc.perform(post("/api/v1/account/delete").header("Authorization","Bearer "+owner).contentType("application/json").content(json.writeValueAsBytes(Map.of("password",PASSWORD,"confirmation","DELETE MY ACCOUNT")))).andExpect(status().isNoContent());
        assertThat(db.queryForObject("select count(*) from resume_original_pdfs where resume_id=?",Integer.class,id)).isZero();assertThat(download(otherResume,other)).isEqualTo(source);
    }
    @Test void corruptedAndMissingRetainedFilesFailRatherThanSilentlyReformatting()throws Exception{
        var resume=upload(owner);long id=resume.get("id").asLong();db.update("update resume_original_pdfs set bytes=? where resume_id=?",new byte[]{1,2,3},id);
        mvc.perform(get("/api/v1/resumes/"+id+"/document/pdf").param("revision",resume.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
        db.update("delete from resume_original_pdfs where resume_id=?",id);
        mvc.perform(get("/api/v1/resumes/"+id+"/document/pdf").param("revision",resume.get("revision").asText()).header("Authorization","Bearer "+owner)).andExpect(status().isConflict());
    }
    @Test void activePdfsAreRejectedWithoutSavingAnOriginal()throws Exception{
        try(var pdf=org.apache.pdfbox.Loader.loadPDF(source);var output=new ByteArrayOutputStream()){
            pdf.getDocumentCatalog().setOpenAction(new org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript("app.alert('synthetic test')"));pdf.save(output);
            mvc.perform(multipart("/api/v1/resumes/import").file(new MockMultipartFile("file","Active.pdf","application/pdf",output.toByteArray())).header("Authorization","Bearer "+owner)).andExpect(status().isBadRequest());
        }
    }
}
