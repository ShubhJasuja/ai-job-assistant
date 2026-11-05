package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ResumeRevisionTest {
    @Test void pdfWrappedBulletCannotLoseItsContinuationDuringReordering(){
        String original="Projects\n- Prepared invoice reports.\n- Built Java services using\nSpring Boot and PostgreSQL.\n\nSkills\nJava, Spring Boot, PostgreSQL";
        var plan=ResumeRevision.local(original,"Requirements: Develop Java services using Spring Boot and PostgreSQL.");
        String result=ResumeRevision.apply(original,plan,true).text();
        assertTrue(result.contains("- Prepared invoice reports.\n- Developed Java services using\nSpring Boot and PostgreSQL."));
        assertEquals(original.split("\\R").length,result.split("\\R").length);
    }
    @Test void localRefinesFirstPersonAndResponsibilityStatementsFromImportedText() {
        String original="Asha Rao\nExperience\nI was responsible for developing Java services in order to support 20 clients.\nResponsible for managing supplier invoices using Excel.\n- Utilizing PostgreSQL for reports";
        var result=ResumeRevision.apply(original,ResumeRevision.local(original,"Required Java services, supplier invoices, Excel and PostgreSQL reports"),true);
        assertTrue(result.text().contains("Was responsible for developing Java services to support 20 clients."));
        assertTrue(result.text().contains("Responsible for managing supplier invoices using Excel."));
        assertTrue(result.text().contains("- Using PostgreSQL for reports"));
        assertTrue(result.notes().isEmpty());
    }
    @Test void verifierCannotTurnAResponsibilityIntoAnAccomplishment() {
        String original = "- Responsible for developing Java services";
        var plan = new ResumeRevision.Plan(List.of(0),List.of(
            new ResumeRevision.Edit(0,"- Developed Java services",List.of(0))),java.util.Set.of(0));
        assertEquals(original, ResumeRevision.apply(original,plan,true).text());
    }
    @Test void aiGrammarAndConservativeVerbFormsPassWithoutImportingJobRequirements() {
        String original="- I designed Java services while testing 20 requests.";
        var result=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(
            new ResumeRevision.Edit(0,"- Designed Java services and tested 20 requests.",List.of(0)))),true);
        assertEquals("- Designed Java services and tested 20 requests.",result.text());
        assertTrue(result.notes().isEmpty());
    }
    @Test void assistanceSeniorityAndUnrelatedBlocksAreStillProtected() {
        String original="- Assisted with Java services for 20 clients\n\n- Led Kubernetes deployment";
        for(var edit:List.of(new ResumeRevision.Edit(0,"- Led Java services for 20 clients",List.of(0)),
                new ResumeRevision.Edit(0,"- Assisted with Java Kubernetes services for 20 clients",List.of(0,2)),
                new ResumeRevision.Edit(0,"- Assisted with advanced Java services for 20 clients",List.of(0)))) {
            if(edit.evidenceIds().size()>1)assertThrows(org.springframework.web.server.ResponseStatusException.class,
                ()->ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0,2),List.of(edit)),true));
            else assertEquals(original,ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0,2),List.of(edit)),true).text());
        }
    }
    @Test void laterRepeatedEvidenceDoesNotReduceStrongestProminence() {
        String original="- Developed Java services\n- Prepared reports";
        var baseline=ResumeReview.compare(original,original,"Required Java services");
        var repeated=ResumeReview.compare(original,original+"\n- Developed Java services","Required Java services");
        assertEquals(baseline.tailoredScore(),repeated.tailoredScore());
    }
    @Test void punctuationDoesNotChangeSkillEvidence() {
        assertEquals(ResumeRevision.concepts("Java PostgreSQL"),ResumeRevision.concepts("Java, PostgreSQL."));
        assertTrue(ResumeRevision.concepts("C++ C# Node.js").containsAll(List.of("c++","c#","node.js")));
        assertTrue(ResumeReview.compare("- Developed Node.js services","- Developed Node.js services","Required Node.js services.").requiredTerms().contains("node.js"));
    }
    @Test void localImprovesWeakWordingWithoutInventingSkills() {
        String original="Java developer\nProjects\n- Created Java services and utilized PostgreSQL\n- Prepared monthly reports";
        var result=ResumeRevision.apply(original,ResumeRevision.local(original,"Required Java services PostgreSQL"),true);
        assertTrue(result.text().contains("- Developed Java services and used PostgreSQL"));
        assertTrue(original.contains("Created"));
        var review=ResumeReview.compare(original,result.text(),"Required Java services PostgreSQL");
        assertEquals(review.tailoredScore()-review.originalScore(),review.improvement());
        assertEquals(0,review.improvement());
        assertFalse(review.changes().isEmpty());
    }
    @Test void strongAndUnrelatedResumesHonestlyRemainUnchanged() {
        for(String resume:List.of("- Developed Java services", "- Prepared accounting reports")) {
            var result=ResumeRevision.apply(resume,ResumeRevision.local(resume,"Required Java services"),true);
            assertEquals(resume,result.text());
            assertEquals(0,ResumeReview.compare(resume,result.text(),"Required Java services").improvement());
        }
    }
    @Test void rejectsInventedTechnologyMetricsAndLostNegation() {
        String original="- Developed Java services without downtime for 20 clients";
        for(String edit:List.of(original+" using Kubernetes", original.replace("20","50"),original.replace("without ",""))) {
            var result=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,edit,List.of(0)))),true);
            assertEquals(original,result.text());assertFalse(result.notes().isEmpty());
        }
    }
    @Test void scoringIsReproducibleAndDoesNotRewardKeywordStuffing() {
        String original="- Prepared reports\n- Developed Java services";
        String jd="Required Java services. Preferred PostgreSQL";
        var a=ResumeReview.compare(original,original,jd);
        assertEquals(a,ResumeReview.compare(original,original,jd));
        var repeated=ResumeReview.compare(original,original+" Java Java Java",jd);
        assertEquals(a.tailoredScore(),repeated.tailoredScore());
        assertNull(ResumeReview.compare(original,original+" Kubernetes",jd).tailoredScore());
        assertNull(ResumeReview.compare(original,original,"").improvement());
        String promoted="- Developed Java services\n- Prepared reports";
        assertEquals(0,ResumeReview.compare(original,promoted,jd).improvement());
        assertEquals(0,ResumeReview.compare(promoted,original,jd).improvement());
    }
}
