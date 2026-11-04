package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import com.jobassistant.repository.*;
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
class BrowserAutofillIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired BrowserAutofillExportRepository exports;
    @Autowired ApplicationRepository applications;@Autowired org.springframework.jdbc.core.JdbcTemplate db;
    @org.springframework.boot.test.mock.mockito.SpyBean ResumeDocumentRenderer renderer;
    private String token,other;private JsonNode resume,profile;
    private static final String DESTINATION="https://job-boards.greenhouse.io/owned-fixture/jobs/123";
    @BeforeEach void account()throws Exception{
        token=register();other=register();resume=body(mvc.perform(post("/api/v1/resumes").header("Authorization","Bearer "+token).contentType("application/json").content("{\"title\":\"My default\",\"content\":\"Candidate Example\\n- Built Java reporting tools.\"}")).andExpect(status().isOk()));
        var input=new HashMap<String,Object>();input.put("name","Candidate Example");input.put("email","candidate@example.test");input.put("phone","+91 9000000000");input.put("details",Map.of("given_name","Candidate","family_name","Example"));input.put("skills",List.of("Java"));input.put("defaultResumeId",resume.get("id").asLong());input.put("defaultResumeRevision",resume.get("revision").asLong());input.put("confirmed",true);
        profile=body(mvc.perform(put("/api/v1/application-profile").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input))).andExpect(status().isOk()));
    }
    private String register()throws Exception{return body(mvc.perform(post("/api/v1/auth/register").with(request->{request.setRemoteAddr(UUID.randomUUID().toString());return request;}).contentType("application/json").content(json.writeValueAsBytes(Map.of("email",UUID.randomUUID()+"@example.test","password","Autofill-Fixture-Password1","name","Candidate Example")))).andExpect(status().isOk())).get("accessToken").asText();}
    private JsonNode body(ResultActions action)throws Exception{return json.readTree(action.andReturn().getResponse().getContentAsString());}
    private Map<String,Object> input(String destination){return Map.of("destination",destination,"profileRevision",profile.get("revision").asLong(),"resumeRevision",resume.get("revision").asLong(),"approved",true);}
    private JsonNode prepare()throws Exception{return body(mvc.perform(post("/api/v1/browser-autofill/package").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input(DESTINATION)))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")));}
    private JsonNode details()throws Exception{return body(mvc.perform(post("/api/v1/browser-autofill/details").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("destination",DESTINATION,"profileRevision",profile.get("revision").asLong(),"approved",true)))).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")));}
    @Test void contactOnlySnapshotNeedsNoResumeAndNeverRendersOrTransfersOne()throws Exception{
        var input=Map.of("name","Candidate Example","email","candidate@example.test","details",Map.of("given_name","Candidate","family_name","Example","linkedin","https://www.linkedin.com/in/candidate-example","portfolio","https://candidate.example.test"),"skills",List.of(),"confirmed",true,"revision",profile.get("revision").asLong());
        profile=body(mvc.perform(put("/api/v1/application-profile").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input))).andExpect(status().isOk()));
        org.mockito.Mockito.clearInvocations(renderer);long count=applications.count();var packet=details();
        assertThat(packet.get("schemaVersion").asInt()).isEqualTo(3);assertThat(packet.get("resume").isNull()).isTrue();assertThat(packet.get("resumeId").isNull()).isTrue();assertThat(packet.get("resumeRevision").isNull()).isTrue();
        assertThat(packet.at("/candidate/details/linkedin").asText()).isEqualTo("https://www.linkedin.com/in/candidate-example");assertThat(packet.at("/candidate/details/portfolio").asText()).isEqualTo("https://candidate.example.test");
        org.mockito.Mockito.verifyNoInteractions(renderer);assertThat(exports.findById(packet.get("exportId").asText()).orElseThrow().isContactOnly()).isTrue();
        mvc.perform(post("/api/v1/browser-autofill/check").header("Authorization","Bearer "+other).contentType("application/json").content(json.writeValueAsBytes(check(packet)))).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/browser-autofill/check").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(check(packet)))).andExpect(status().isOk());
        var report=Map.of("snapshot",check(packet),"filledFields",4,"manualFields",1);
        mvc.perform(post("/api/v1/browser-autofill/report").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(report))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/browser-autofill/report").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(report))).andExpect(status().isConflict());assertThat(applications.count()).isEqualTo(count);
    }
    @Test void contactSharingStillRequiresConsentAuthenticationAndAnUnchangedProfile()throws Exception{
        for(boolean approved:List.of(false,true))mvc.perform(post("/api/v1/browser-autofill/details").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("destination",approved?"https://example.test/jobs/123":DESTINATION,"profileRevision",profile.get("revision").asLong(),"approved",approved)))).andExpect(status().is(approved?422:400));
        mvc.perform(post("/api/v1/browser-autofill/details").contentType("application/json").content(json.writeValueAsBytes(Map.of("destination",DESTINATION,"profileRevision",profile.get("revision").asLong(),"approved",true)))).andExpect(status().isUnauthorized());
        var packet=details();db.update("update application_identities set revision=revision+1 where user_id=?",exports.findById(packet.get("exportId").asText()).orElseThrow().getUser().getId());
        mvc.perform(post("/api/v1/browser-autofill/check").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(check(packet)))).andExpect(status().isConflict());
    }
    private Map<String,Object> check(JsonNode packet){return Map.of("exportId",packet.get("exportId").asText(),"payloadHash",packet.get("payloadHash").asText(),"destination",packet.get("destination").asText());}
    @Test void defaultsProduceRealPdfAndAnAuditWithoutCreatingOrSubmittingAnApplication()throws Exception{
        long count=applications.count();var packet=prepare();assertThat(packet.get("schemaVersion").asInt()).isEqualTo(2);assertThat(packet.has("draftId")).isFalse();assertThat(packet.has("accessToken")).isFalse();assertThat(packet.at("/candidate/details/given_name").asText()).isEqualTo("Candidate");
        byte[] bytes=Base64.getDecoder().decode(packet.at("/resume/base64").asText());try(var pdf=org.apache.pdfbox.Loader.loadPDF(bytes)){assertThat(new org.apache.pdfbox.text.PDFTextStripper().getText(pdf)).contains("Built Java reporting tools");}assertThat(applications.count()).isEqualTo(count);
        mvc.perform(post("/api/v1/browser-autofill/check").header("Authorization","Bearer "+other).contentType("application/json").content(json.writeValueAsBytes(check(packet)))).andExpect(status().isNotFound());
        var report=Map.of("snapshot",check(packet),"filledFields",3,"manualFields",2);mvc.perform(post("/api/v1/browser-autofill/report").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(report))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/browser-autofill/report").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(report))).andExpect(status().isConflict());var audit=exports.findById(packet.get("exportId").asText()).orElseThrow();assertThat(audit.getReportedFilledFields()).isEqualTo(3);assertThat(audit.getReportedManualFields()).isEqualTo(2);assertThat(applications.count()).isEqualTo(count);
    }
    @Test void changedAndExpiredSnapshotsCannotAuthorizeFilling()throws Exception{
        var packet=prepare();mvc.perform(put("/api/v1/resumes/"+resume.get("id").asLong()).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(Map.of("title","Changed","content","Different source content.","revision",resume.get("revision").asLong())))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/browser-autofill/check").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(check(packet)))).andExpect(status().isConflict());
        db.update("update browser_autofill_exports set expires_at=? where id=?",java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(1)),packet.get("exportId").asText());mvc.perform(post("/api/v1/browser-autofill/check").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(check(packet)))).andExpect(status().isConflict());
    }
    @Test void unsupportedDestinationsAndMissingConsentAreRejected()throws Exception{
        for(String url:List.of("http://job-boards.greenhouse.io/owned/jobs/123","https://127.0.0.1/jobs/123","https://job-boards.greenhouse.io.evil.example/owned/jobs/123","https://user:secret@job-boards.greenhouse.io/owned/jobs/123","https://jobs.lever.co/sign-in"))mvc.perform(post("/api/v1/browser-autofill/package").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input(url)))).andExpect(status().isUnprocessableEntity());
        var denied=new HashMap<>(input(DESTINATION));denied.put("approved",false);mvc.perform(post("/api/v1/browser-autofill/package").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(denied))).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/browser-autofill/package").contentType("application/json").content(json.writeValueAsBytes(input(DESTINATION)))).andExpect(status().isUnauthorized());
    }
    @Test void canonicalizationKeepsMeaningfulParametersAndRejectsAnotherJob(){assertThat(BrowserAutofillService.destination(DESTINATION+"/?utm_source=test&b=two&a=one#application")).isEqualTo(DESTINATION+"?a=one&b=two");assertThat(BrowserAutofillService.destination(DESTINATION+"?form=alternate")).isNotEqualTo(DESTINATION);}
    @Test void recoverableErrorsUsePlainMessagesWithTheOriginalHttpStatus()throws Exception{
        mvc.perform(post("/api/v1/browser-autofill/package").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input("https://example.com/unsupported")))).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.message").value("Open a supported hosted Greenhouse or Lever job application. Other pages require manual completion."));
    }
    @Test void aChangeDuringRenderingCannotEscapeThroughTheOpenPersistenceContext()throws Exception{
        long count=exports.count();org.mockito.Mockito.doAnswer(call->{db.update("update resumes set content=?,revision=revision+1 where id=?","Changed during rendering.",resume.get("id").asLong());return call.callRealMethod();}).when(renderer).pdf(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.nullable(ResumeDesign.class));
        mvc.perform(post("/api/v1/browser-autofill/package").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsBytes(input(DESTINATION)))).andExpect(status().isConflict());assertThat(exports.count()).isEqualTo(count);
    }
}
