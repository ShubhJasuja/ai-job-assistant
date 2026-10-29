package com.jobassistant.service;

import com.fasterxml.jackson.databind.*;
import com.jobassistant.entity.*;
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
class ApplicationIdentityIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired ApplicationIdentityRepository identities;
    @Autowired UserRepository users;@Autowired CandidateProfileRepository profiles;@Autowired JobRepository jobs;
    @Autowired org.springframework.transaction.PlatformTransactionManager manager;
    private String token,other,email;private JsonNode resume;
    @BeforeEach void seed()throws Exception{
        email="identity-"+UUID.randomUUID()+"@example.test";token=register(email);other=register("other-"+email);
        resume=json.readTree(mvc.perform(post("/api/v1/resumes").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(Map.of("title","Confirmed skills","content","Asha Rao\nExperience\n- Built Java and SQL reporting.\n- Used React.js for supplier reporting.")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    private String register(String address)throws Exception{
        return json.readTree(mvc.perform(post("/api/v1/auth/register").with(request->{request.setRemoteAddr(UUID.randomUUID().toString());return request;}).contentType("application/json").content(json.writeValueAsString(Map.of("name","Asha Rao","email",address,"password","Identity-Fixture-Password1")))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }
    private Map<String,Object> input(){
        Map<String,Object> input=new HashMap<>();input.put("name","Asha Rao");input.put("email",email);input.put("phone","+91 9000000000");input.put("details",Map.of("given_name","Asha","family_name","Rao","phone_country","India"));input.put("defaultResumeId",resume.get("id").asLong());input.put("defaultResumeRevision",resume.get("revision").asLong());input.put("skills",List.of("Java","SQL","React.js"));input.put("confirmed",true);return input;
    }
    private ResultActions save(Map<String,Object> input,String auth)throws Exception{return mvc.perform(put("/api/v1/application-profile").header("Authorization","Bearer "+auth).contentType("application/json").content(json.writeValueAsString(input)));}
    @Test void reusableDetailsRequireConfirmationOwnershipAndCurrentResumeRevision()throws Exception{
        mvc.perform(get("/api/v1/application-profile")).andExpect(status().isUnauthorized());
        var input=input();input.put("confirmed",false);save(input,token).andExpect(status().isBadRequest());input.put("confirmed",true);
        save(input,other).andExpect(status().isNotFound());input.put("defaultResumeRevision",99);save(input,token).andExpect(status().isConflict());input.put("defaultResumeRevision",resume.get("revision").asLong());
        mvc.perform(get("/api/v1/application-profile/resumes/"+resume.get("id").asLong()+"/suggestions").header("Authorization","Bearer "+other)).andExpect(status().isNotFound());
        var result=json.readTree(save(input,token).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());assertThat(result.get("resumeStatus").asText()).isEqualTo("READY");
        save(input,token).andExpect(status().isConflict());
        var otherView=json.readTree(mvc.perform(get("/api/v1/application-profile").header("Authorization","Bearer "+other)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());assertThat(otherView.get("defaultResumeId").isNull()).isTrue();
    }
    @Test void unsupportedSkillsAndUnsafeLinksNeverBecomeReusableFacts()throws Exception{
        var input=input();input.put("skills",List.of("Kubernetes"));save(input,token).andExpect(status().isUnprocessableEntity());input.put("skills",List.of("Java"));input.put("details",Map.of("portfolio","javascript:alert(1)"));save(input,token).andExpect(status().isUnprocessableEntity());
        input.put("details",Map.of("legal_answer","inferred"));save(input,token).andExpect(status().isBadRequest());
    }
    @Test void nonTechnicalResumeSuggestionsKeepActualTextAndNeverInferYearsOrMissingSkills()throws Exception{
        mvc.perform(put("/api/v1/resumes/"+resume.get("id").asLong()).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(Map.of("title","Finance original","content","Asha Rao\n- Prepared accounting reports in Excel.\n- Managed payroll records.","revision",resume.get("revision").asLong())))).andExpect(status().isOk());
        var suggestions=json.readTree(mvc.perform(get("/api/v1/application-profile/resumes/"+resume.get("id").asLong()+"/suggestions").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(suggestions.get("skills").toString()).contains("Accounting","Excel","Payroll").doesNotContain("Kubernetes","Java");assertThat(suggestions.has("experienceYears")).isFalse();assertThat(suggestions.get("name").asText()).isEmpty();assertThat(suggestions.get("content").asText()).contains("Asha Rao");
    }
    @Test void changedResumeContentPausesItsEvidenceButTitleOnlyChangesDoNot()throws Exception{
        save(input(),token).andExpect(status().isOk());long id=resume.get("id").asLong();
        resume=json.readTree(mvc.perform(put("/api/v1/resumes/"+id).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(Map.of("title","Renamed only","content",resume.get("content").asText(),"revision",resume.get("revision").asLong())))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var stillReady=json.readTree(mvc.perform(get("/api/v1/application-profile").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());assertThat(stillReady.get("resumeStatus").asText()).isEqualTo("READY");
        mvc.perform(put("/api/v1/resumes/"+id).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(Map.of("title","Changed evidence","content","Asha Rao\n- Used Python for reporting.","revision",resume.get("revision").asLong())))).andExpect(status().isOk());
        var changed=json.readTree(mvc.perform(get("/api/v1/application-profile").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());assertThat(changed.get("resumeStatus").asText()).isEqualTo("CHANGED");
    }
    @Test void deletingDefaultOrClearingDetailsPreservesTheOtherPrivateResources()throws Exception{
        save(input(),token).andExpect(status().isOk());
        var otherInput=input();otherInput.remove("defaultResumeId");otherInput.remove("defaultResumeRevision");otherInput.put("skills",List.of());otherInput.put("email","other-"+email);save(otherInput,other).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/resumes/"+resume.get("id").asLong()).header("Authorization","Bearer "+token)).andExpect(status().isOk());
        var cleared=json.readTree(mvc.perform(get("/api/v1/application-profile").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());assertThat(cleared.get("defaultResumeId").isNull()).isTrue();
        mvc.perform(delete("/api/v1/application-profile").header("Authorization","Bearer "+token)).andExpect(status().isOk());
        assertThat(users.findByEmail(email)).isPresent();assertThat(identities.findById(users.findByEmail(email).orElseThrow().getId())).isEmpty();
        assertThat(identities.findById(users.findByEmail("other-"+email).orElseThrow().getId())).isPresent();
    }
    @Test void databaseRankingUsesConfirmedResumeBeforePaginationAndDeduplicatesSkillAliases()throws Exception{
        save(input(),token).andExpect(status().isOk());String company="Ranking-"+UUID.randomUUID();
        new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(tx->{
            for(var entry:Map.of("Two evidenced skills",List.of("Java","SQL"),"Alias duplicates",List.of("React","React.js","ReactJS"),"Newest unmatched",List.of("Kubernetes")).entrySet()){
                var job=Job.builder().title(entry.getKey()).company(company).description("Role requirements").location("India").source("manual").sourceJobId(UUID.randomUUID().toString()).isActive(true).postedDate(java.time.LocalDate.now()).publicationBasis("DATE").jobSkills(new ArrayList<>()).build();
                entry.getValue().forEach(skill->job.getJobSkills().add(JobSkill.builder().job(job).skill_name(skill).build()));jobs.saveAndFlush(job);
            }
        });
        var page=json.readTree(mvc.perform(get("/api/v1/discovery/page").param("company",company).param("sort","RELEVANCE").param("limit","1").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(page.get("totalElements").asInt()).isEqualTo(3);assertThat(page.at("/items/0/title").asText()).isEqualTo("Two evidenced skills");assertThat(page.at("/items/0/explanation").asText()).contains("user-confirmed");
    }
    @Test void rankingDoesNotSilentlyIgnoreConfirmedProfileSkillsAfterTheTwelfthEntry()throws Exception{
        String company="Many-skills-"+UUID.randomUUID();
        new org.springframework.transaction.support.TransactionTemplate(manager).executeWithoutResult(tx->{
            var owner=users.findByEmail(email).orElseThrow();var profile=profiles.findByUserId(owner.getId()).orElseThrow();profile.getSkills().clear();
            for(int i=1;i<=16;i++)profile.getSkills().add(Skill.builder().profile(profile).name("Skill "+i).build());profiles.saveAndFlush(profile);
            for(int i=0;i<2;i++){
                var job=Job.builder().title(i==0?"Newest unrelated":"Sixteenth skill match").company(company).description("Role requirements").location("India").source("manual").sourceJobId(UUID.randomUUID().toString()).isActive(true).postedDate(java.time.LocalDate.now().minusDays(i)).publicationBasis("DATE").jobSkills(new ArrayList<>()).build();
                job.getJobSkills().add(JobSkill.builder().job(job).skill_name(i==0?"Unrelated":"Skill 16").build());jobs.saveAndFlush(job);
            }
        });
        var page=json.readTree(mvc.perform(get("/api/v1/discovery/page").param("company",company).param("sort","RELEVANCE").param("limit","1").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(page.at("/items/0/title").asText()).isEqualTo("Sixteenth skill match");
    }
}
