package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ResumeRevisionTest {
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
        assertTrue(ResumeReview.compare(original,promoted,jd).improvement()>0);
        assertTrue(ResumeReview.compare(promoted,original,jd).improvement()<0);
    }
}
