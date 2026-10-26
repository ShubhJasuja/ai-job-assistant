package com.jobassistant.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class EntitySerializationTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void profileAndApplicationResponsesExcludePasswordsAndRelationshipCycles() throws Exception {
        User user = User.builder().id(1L).passwordHash("test-hash-must-stay-private").build();
        CandidateProfile profile = CandidateProfile.builder().user(user).build();
        profile.getEducations().add(Education.builder().profile(profile).degree("BSc").build());
        profile.getExperiences().add(Experience.builder().profile(profile).build());
        profile.getProjects().add(Project.builder().profile(profile).build());
        profile.getSkills().add(Skill.builder().profile(profile).build());
        profile.setPreferences(Preferences.builder().profile(profile).build());
        String json = mapper.writeValueAsString(profile);
        assertThat(json).contains("BSc").doesNotContain("passwordHash", "test-hash-must-stay-private", "\"profile\"");
        Job job = Job.builder().title("Engineer").build();
        job.getJobSkills().add(JobSkill.builder().job(job).skill_name("Java").build());
        String application = mapper.writeValueAsString(Application.builder().user(user).job(job).build());
        assertThat(application).contains("Java").doesNotContain("passwordHash", "test-hash-must-stay-private");
    }
}
