package com.jobassistant.service;
import com.jobassistant.entity.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class MatchingAccuracyTest {
    final MatchingEngine engine=new MatchingEngine(new MatchingProperties());
    @Test void unknownInformationDoesNotEarnPoints(){assertEquals(0,engine.compute(new User(),CandidateProfile.builder().build(),Job.builder().build()).getScore());}
    @Test void sqlDoesNotProvePostgresAndJavaDoesNotProveJavascript(){var p=CandidateProfile.builder().skills(List.of(Skill.builder().name("SQL").build(),Skill.builder().name("Java").build())).build();var j=Job.builder().jobSkills(List.of(JobSkill.builder().skill_name("PostgreSQL").build(),JobSkill.builder().skill_name("JavaScript").build())).build();assertEquals(0,engine.compute(new User(),p,j).getScore());}
    @Test void aliasesAreDeduplicated(){var p=CandidateProfile.builder().skills(List.of(Skill.builder().name("React").build())).build();var j=Job.builder().jobSkills(List.of(JobSkill.builder().skill_name("React").build(),JobSkill.builder().skill_name("React.js").build())).build();assertEquals(40,engine.compute(new User(),p,j).getScore());}
    @Test void explicitYearsAreNotLevelCategoriesAndMoreExperienceIsNotPenalized(){var p=CandidateProfile.builder().experienceYears(8).build();var j=Job.builder().description("At least 3-5 years of software development experience required.").build();assertEquals(20,engine.compute(new User(),p,j).getScore());p.setExperienceYears(2);assertEquals(0,engine.compute(new User(),p,j).getScore());}
    @Test void overlappingExperienceIsNotDoubleCounted(){var p=CandidateProfile.builder().experiences(List.of(Experience.builder().startDate(LocalDate.of(2020,1,1)).endDate(LocalDate.of(2023,1,1)).build(),Experience.builder().startDate(LocalDate.of(2022,1,1)).endDate(LocalDate.of(2024,1,1)).build())).build();assertEquals(4,MatchingEngine.candidateYears(p));}
    @Test void indiaAndMultiplePreferencesRecognizeCitiesWithoutSubstringFalseMatches(){assertTrue(JobLocations.matches("Pune, Bengaluru","Bangalore"));assertTrue(JobLocations.matches("India","Gurugram"));assertFalse(JobLocations.matches("India","Indianapolis, US"));assertFalse(JobLocations.matches("Delhi","Remote, US only"));}
}
