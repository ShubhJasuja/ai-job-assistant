package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.mock.web.MockMultipartFile;
import java.io.ByteArrayOutputStream;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ResumeTailoringQualityTest {
    private static final String JD="Backend developer\nRequirements\nDevelop RESTful APIs using Java, Spring Boot and PostgreSQL.\nRequired unit testing with JUnit.\nPreferred Docker and Kubernetes.";
    @Test void capitalizedToolContinuationAfterAPrepositionIsEditableButAHeadingIsNot(){
        String original="Projects\n- Built REST APIs using\nSpringBoot and Postgres.\nSkills\nJava";
        var result=ResumeRevision.apply(original,ResumeRevision.local(original,JD),true);
        assertTrue(result.text().contains("Spring Boot and PostgreSQL."));
        assertEquals(List.of(1,2),ResumeRevision.units(original).stream().map(ResumeEvidenceOrder.Bullet::id).toList());
        assertEquals(List.of(0),ResumeRevision.units("- Built services using\nSkills\nJava").stream().map(ResumeEvidenceOrder.Bullet::id).toList());
    }
    @Test void extractedWrappedPdfEvidenceCanBeAlignedWithoutMovingItsContinuationOrEditingContacts(){
        String original="Example Candidate\nprivate@example.test\nProjects\n- Built REST APIs for 20 clients\nusing SpringBoot and Postgres.\nSkills\nJava";
        var result=ResumeRevision.apply(original,ResumeRevision.local(original,JD),true);
        assertTrue(result.text().contains("- Developed RESTful APIs for 20 clients\nusing Spring Boot and PostgreSQL."));
        assertTrue(result.text().startsWith("Example Candidate\nprivate@example.test\nProjects\n"));assertTrue(result.notes().isEmpty());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(3),List.of(new ResumeRevision.Edit(1,"other@example.test",List.of(1)))),true));
    }
    @Test void actualPdfBackendEvidenceIsRewordedPromotedAndScoresHigherWithoutMissingSkills() throws Exception {
        byte[] bytes;
        try(var document=new PDDocument();var output=new ByteArrayOutputStream()){
            var page=new PDPage();document.addPage(page);
            try(var content=new PDPageContentStream(document,page)){
                content.beginText();content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),10);content.setLeading(15);content.newLineAtOffset(40,740);
                for(String line:List.of("Example Candidate","Projects","- Built a frontend dashboard with ReactJS.","- Built REST APIs using SpringBoot and Postgres for 20 clients.","- Wrote unit tests with Java and JUnit.","Skills","Java, SpringBoot, Postgres, REST")){content.showText(line);content.newLine();}content.endText();
            }
            document.save(output);bytes=output.toByteArray();
        }
        String original=new ResumeTextExtractor().extract(new MockMultipartFile("file","backend.pdf","application/pdf",bytes));
        var result=ResumeRevision.apply(original,ResumeRevision.local(original,JD),true);
        assertTrue(result.notes().isEmpty());
        assertTrue(result.text().contains("- Developed RESTful APIs using Spring Boot and PostgreSQL for 20 clients."));
        assertTrue(result.text().indexOf("RESTful")<result.text().indexOf("frontend dashboard"));
        assertTrue(original.contains("Built REST APIs using SpringBoot and Postgres"));
        assertFalse(result.text().contains("Kubernetes"));assertFalse(result.text().contains("Docker"));
        var review=ResumeReview.compare(original,result.text(),JD);
        assertTrue(review.improvement()>0,review.toString());assertEquals("relevance-v5",review.algorithm());assertTrue(review.unsupportedTerms().isEmpty());
        assertTrue(review.missingTerms().containsAll(List.of("docker","kubernetes")));
        assertFalse(review.requiredTerms().contains("developer"));assertFalse(review.requiredTerms().contains("backend"));
    }
    @Test void aliasesAreEquivalentAndIdempotentButNeverSupplyAnUnevidencedSkill(){
        String text="- Built a NodeJS service using Postgres and ReactJS";
        String aligned=ResumeTerminology.align(text,"Required Node.js, PostgreSQL and React.js");
        assertEquals("- Built a Node.js service using PostgreSQL and React.js",aligned);
        assertEquals(aligned,ResumeTerminology.align(aligned,"Required Node.js, PostgreSQL and React.js"));
        assertEquals(ResumeRevision.concepts(text),ResumeRevision.concepts(aligned));
        assertEquals(text,ResumeTerminology.align(text,"Required Kubernetes and Java"));
    }
    @Test void reviewOfPromotedAndRewordedEvidenceRestoresItsOwnSourceNotAnUnrelatedBullet(){
        String original="- Prepared reports\n- Built REST APIs using Postgres";
        String proposed=ResumeRevision.apply(original,ResumeRevision.local(original,"Develop RESTful APIs using PostgreSQL"),true).text();
        var change=ResumeReview.compare(original,proposed,"Develop RESTful APIs using PostgreSQL").changes().getFirst();
        assertEquals("Reordered and reworded",change.type());assertEquals("- Built REST APIs using Postgres",change.before());assertEquals(1,change.line());
    }
    @Test void naturalEquivalentAiWordingPassesWhileTechnologySeniorityAndMetricsRemainProtected(){
        String original="- Built REST APIs with SpringBoot and Postgres for 20 clients";
        for(String after:List.of("- Developed RESTful APIs with Spring Boot and PostgreSQL for 50 clients", "- Led RESTful APIs with Spring Boot and PostgreSQL for 20 clients", "- Developed RESTful APIs with Spring Boot and Kubernetes for 20 clients")){
            assertEquals(original,ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,after,List.of(0)))),true).text());
        }
        var safe=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,"- Developed RESTful APIs with Spring Boot and PostgreSQL for 20 clients",List.of(0)))),true);
        assertNotEquals(original,safe.text());assertTrue(safe.notes().isEmpty());
    }
    @Test void repeatedOrSwappedNumbersAndDroppedRepeatedNegationCannotPassAsTheSameFacts(){
        String original="- Built 2 Java APIs for 20 clients without downtime and without retries";
        for(String after:List.of(original.replace("2 Java APIs for 20 clients","20 Java APIs for 2 clients"),original+" and 20 clients",original.replace("and without retries","and retries"))){
            var result=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,after,List.of(0)))),true);
            assertEquals(original,result.text());assertFalse(result.notes().isEmpty());
        }
        String budget="- Managed a $20 budget with -2% change for Java tests";
        for(String after:List.of(budget.replace("$20","₹20"),budget.replace("-2%","2%"))){
            assertEquals(budget,ResumeRevision.apply(budget,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,after,List.of(0)))),true).text());
        }
    }
    @Test void removingThePhraseInOrderToDoesNotPermitLosingActualOrderExecutionEvidence(){
        String original="- Built Java order execution services in order to support 20 clients";
        var safe=ResumeRevision.apply(original,ResumeRevision.local(original,"Develop Java order execution services"),true);
        assertTrue(safe.text().contains("order execution services to support 20 clients"));
        var missing=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,"- Developed Java execution services to support 20 clients",List.of(0)))),true);
        assertEquals(original,missing.text());assertFalse(missing.notes().isEmpty());
    }
    @Test void sparseNontechnicalEvidenceIsTailoredWithoutImportingTheJobRequirements(){
        String original="Experience\n- Prepared weekly reports\n- Responsible for testing invoice reconciliation using Excel";
        var result=ResumeRevision.apply(original,ResumeRevision.local(original,"Required invoice reconciliation using Excel. Preferred payroll."),true);
        assertEquals("Experience\n- Responsible for testing invoice reconciliation using Excel\n- Prepared weekly reports",result.text());
        assertFalse(result.text().contains("payroll"));assertEquals(0,ResumeReview.compare(original,result.text(),"Required invoice reconciliation using Excel. Preferred payroll.").improvement());
    }
    @Test void pdfBulletsWithoutSpacesAreRecognizedAndHeadersAndContactsStayIntact(){
        String original="Example Candidate\nprivate@example.test\nProjects\n•Created Java services using Postgres\n•Prepared reports\nEducation\nBSc Computer Science";
        String result=ResumeRevision.apply(original,ResumeRevision.local(original,"Required Java services using PostgreSQL"),true).text();
        assertTrue(result.contains("•Developed Java services using PostgreSQL"));assertTrue(result.startsWith("Example Candidate\nprivate@example.test\nProjects\n"));assertTrue(result.endsWith("Education\nBSc Computer Science"));
    }
    @Test void localRemovesProjectNarrationInsteadOfOnlySwappingVerbs(){
        String original="Projects\n- Worked on a project where I used Java to build a TCP server handling SET, GET and TTL commands.";
        String result=ResumeRevision.apply(original,ResumeRevision.local(original,"Requirements\nDevelop a Java TCP server handling SET, GET and TTL commands."),true).text();
        assertEquals("Projects\n- Developed a TCP server handling SET, GET and TTL commands using Java.",result);
        assertFalse(result.contains("Worked on a project"));
    }
    @Test void shortPluralEvidenceDoesNotBecomeAFalseMissingRequirement(){
        var analysis=ResumeReview.compare("- Built Java APIs for keys","- Built Java APIs for keys","Requirements\nJava API and key access.");
        assertTrue(analysis.matchedTerms().containsAll(List.of("api","key")));
        assertFalse(analysis.missingTerms().contains("api"));
        assertEquals(0,analysis.improvement());
    }
    @Test void concurrencyNounAndAdjectiveRepresentTheSameExistingEvidence(){
        var analysis=ResumeReview.compare("- Used JUnit to test concurrency","- Used JUnit to test concurrency","Requirements\nConcurrent data access.");
        assertTrue(analysis.matchedTerms().contains("concurrent"));
        assertEquals(0,analysis.improvement());
    }
    @Test void requirementContextCanImproveWithoutAddingFactsAndReorderingAloneCannot(){
        String original="- Created REST endpoints.\n- Used Java and SpringBoot for a service backed by Postgres.";
        String revised="- Implemented Java RESTful endpoints using Spring Boot and PostgreSQL.\n- Used Java and SpringBoot for a service backed by Postgres.";
        String jd="Requirements\nJava RESTful endpoints using Spring Boot and PostgreSQL.";
        assertTrue(ResumeReview.compare(original,revised,jd).improvement()>0);
        String reordered="- Used Java and SpringBoot for a service backed by Postgres.\n- Created REST endpoints.";
        assertEquals(0,ResumeReview.compare(original,reordered,jd).improvement());
        assertEquals(ResumeReview.compare(original,revised,jd).tailoredScore(),ResumeReview.compare(original,revised+"\n- Implemented Java RESTful endpoints using Spring Boot and PostgreSQL.",jd).tailoredScore());
    }
    @Test void productCapabilitiesAreNotConfusedWithCandidateAssistanceAndSupportedThreadSafetyIsAllowed(){
        String original="- Built a TCP server handling GET and SET commands.\n- I wrote code with ConcurrentHashMap so multiple clients can read and write keys safely.";
        String capabilities="- Built a TCP server supporting GET and SET commands.";
        String access="- Implemented thread-safe reads and writes for multiple clients using ConcurrentHashMap.";
        var result=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0,1),List.of(new ResumeRevision.Edit(0,capabilities,List.of(0)),new ResumeRevision.Edit(1,access,List.of(1))),java.util.Set.of(0,1)),true);
        assertEquals(capabilities+"\n"+access,result.text());
        assertTrue(result.notes().isEmpty());
        assertTrue(ResumeRevision.groundedShape(original.split("\n")[1],access.replace("thread-safe","thread\u2011safe"),original));
        assertTrue(ResumeRevision.cosmetic("- Stored invoices in MySQL using JDBC","- Persisted invoices in MySQL via JDBC"));
        assertFalse(ResumeRevision.cosmetic("- I wrote code in Java for processing invoices.","- Implemented Java invoice processing."));
    }
    @Test void semanticApprovalCannotOverrideMetricsNegationAssistanceOrTechnologyChecks(){
        String original="- Assisted with Java services for 20 clients without downtime";
        for(String after:List.of(original.replace("20","50"),original.replace("Assisted","Led"),original+" using Kubernetes",original+" using a background thread",original.replace("without ",""))){
            var result=ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,after,List.of(0))),java.util.Set.of(0)),true);
            assertEquals(original,result.text());
        }
    }
    @Test void semanticApprovalCannotAddCapacityQualifiersOrChangeWhatAMetricMeasures(){
        String original="- Built Java services for 20 clients";
        for(String after:List.of("- Built Java services for up to 20 concurrent clients","- Built Java services for 20 concurrent clients","- Built Java services for 20 requests")){
            assertEquals(original,ResumeRevision.apply(original,new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,after,List.of(0))),java.util.Set.of(0)),true).text());
        }
        assertTrue(ResumeRevision.groundedShape("- Created REST endpoints using JUnit","- Created REST API endpoints using Junit","- Created REST endpoints using JUnit"));
    }
    @Test void rewrittenAndReorderedBulletsMatchTheirOwnMetricsInsteadOfTheirDestination(){
        String original="- Built Java endpoints for 20 clients\n- Created Java endpoints for 50 clients";
        String tailored="- Implemented Java endpoints for 50 clients\n- Built Java endpoints for 20 clients";
        var change=ResumeReview.compare(original,tailored,"Required Java endpoints").changes().getFirst();
        assertEquals("- Created Java endpoints for 50 clients",change.before());
        assertEquals("Reordered and reworded",change.type());
    }
    @Test void scoringIgnoresBenefitsAndNeverRewardsRepetitionOrUnchangedText(){
        String original="- Developed Java services";
        String jd="Requirements\nJava services\nBenefits\nFree lunch and international travel";
        var review=ResumeReview.compare(original,original,jd);assertEquals(0,review.improvement());assertFalse(review.requiredTerms().contains("lunch"));
        assertEquals(review.tailoredScore(),ResumeReview.compare(original,original+" Java Java services services",jd).tailoredScore());
    }
}
