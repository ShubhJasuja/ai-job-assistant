package com.jobassistant.service;
import com.jobassistant.entity.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
class LocalResumeTailorTest {
 @Test void reordersOnlyExistingBulletsAndPreservesEveryClaim(){String original="Experience\n- Prepared reports\n- Built Java services\nEducation\nBSc";var job=Job.builder().title("Engineer").jobSkills(List.of(JobSkill.builder().skill_name("Java").build(),JobSkill.builder().skill_name("Python").build())).build();var result=LocalResumeTailor.build(original,job);assertEquals("Experience\n- Built Java services\n- Prepared reports\nEducation\nBSc",result.getTailoredResume());assertFalse(result.getTailoredResume().contains("Python"));assertEquals(original,result.getOriginalResume());assertFalse(result.isApproved());assertTrue(result.getDiffExplanation().contains("Python"));}
 @Test void javaDoesNotMatchJavascript(){assertFalse(LocalResumeTailor.contains("JavaScript engineer","Java"));}
}
