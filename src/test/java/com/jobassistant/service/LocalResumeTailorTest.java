package com.jobassistant.service;
import com.jobassistant.entity.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class LocalResumeTailorTest {
 @Test void legacyEndpointUsesTheSameJobSpecificWordingAndFactsGuard(){
  String original="- Built REST APIs using SpringBoot and Postgres for 20 clients";
  var job=Job.builder().title("Backend developer").description("Develop RESTful APIs using Spring Boot and PostgreSQL").jobSkills(List.of(JobSkill.builder().skill_name("PostgreSQL").build(),JobSkill.builder().skill_name("Kubernetes").build())).build();
  var result=LocalResumeTailor.build(original,job);assertEquals("- Developed RESTful APIs using Spring Boot and PostgreSQL for 20 clients",result.getTailoredResume());assertEquals(original,result.getOriginalResume());assertFalse(result.isApproved());assertFalse(result.getTailoredResume().contains("Kubernetes"));assertTrue(LocalResumeTailor.contains(original,"PostgreSQL"));
 }
 @Test void reordersOnlyExistingBulletsAndPreservesEveryClaim(){String original="Experience\n- Prepared reports\n- Built Java services\nEducation\nBSc";var job=Job.builder().title("Engineer").jobSkills(List.of(JobSkill.builder().skill_name("Java").build(),JobSkill.builder().skill_name("Python").build())).build();var result=LocalResumeTailor.build(original,job);assertEquals("Experience\n- Built Java services\n- Prepared reports\nEducation\nBSc",result.getTailoredResume());assertFalse(result.getTailoredResume().contains("Python"));assertEquals(original,result.getOriginalResume());assertFalse(result.isApproved());assertTrue(result.getDiffExplanation().contains("Python"));}
 @Test void javaDoesNotMatchJavascript(){assertFalse(LocalResumeTailor.contains("JavaScript engineer","Java"));}
}
