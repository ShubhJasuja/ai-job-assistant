package com.jobassistant.service;

import com.jobassistant.dto.*;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResumeStudioTest {
    @Test void localMatchingSupportsNonTechnicalJobsAndKeepsFactsInTheirSections() {
        String original="Asha\nOperations\n- Prepared monthly reports\n- Managed supplier invoices\nEducation\n- Studied accounting\n- Volunteered at school";
        String result=ResumeEvidenceOrder.apply(original,ResumeEvidenceOrder.localOrder(original,"Operations coordinator responsible for supplier invoices and accounting records."));
        assertEquals("Asha\nOperations\n- Managed supplier invoices\n- Prepared monthly reports\nEducation\n- Studied accounting\n- Volunteered at school",result);
        assertEquals(Arrays.stream(original.split("\n")).sorted().toList(),Arrays.stream(result.split("\n")).sorted().toList());
    }
    @Test void rejectsInventedMissingAndDuplicateAiIds() {
        String text="Header\n- One\n- Two";
        for(var order:List.of(List.of(1,99),List.of(1,1),List.of(1))) assertEquals(502,assertThrows(ResponseStatusException.class,()->ResumeEvidenceOrder.apply(text,order)).getStatusCode().value());
    }
    @Test void paragraphOnlyResumeIsPreservedWithoutInventingClaims() {
        String text="Asha\nManaged customer accounts for two years.";
        assertEquals(text,ResumeEvidenceOrder.apply(text,List.of()));
    }
    @Test void foreignOriginalNeverReachesAi() {
        var resumes=mock(ResumeService.class);var ai=mock(ResumeAiRanker.class);
        when(resumes.getById(3L)).thenThrow(new ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        var service=new ResumeDraftService(resumes,mock(WorkspaceService.class),ai,mock(CurrentUserService.class));
        assertThrows(ResponseStatusException.class,()->service.generate(3L,new ResumeDraftService.Request("Draft","Operations coordinator with supplier invoice responsibilities",ResumeDraftService.Method.AI,true)));
        verifyNoInteractions(ai);
    }
    @Test void aiRequiresConsentAndUnavailableAiNeverCreatesADraft() {
        var resumes=mock(ResumeService.class);var workspace=mock(WorkspaceService.class);var ai=mock(ResumeAiRanker.class);
        when(resumes.getById(3L)).thenReturn(new ResumeResponse(3L,"Original","- Real experience",true));
        var service=new ResumeDraftService(resumes,workspace,ai,mock(CurrentUserService.class));
        assertEquals(400,assertThrows(ResponseStatusException.class,()->service.generate(3L,new ResumeDraftService.Request("Draft","Operations coordinator with supplier invoice responsibilities",ResumeDraftService.Method.AI,false))).getStatusCode().value());
        assertEquals(503,assertThrows(ResponseStatusException.class,()->service.generate(3L,new ResumeDraftService.Request("Draft","Operations coordinator with supplier invoice responsibilities",ResumeDraftService.Method.AI,true))).getStatusCode().value());
        verify(workspace,never()).saveGeneratedDraft(any(),anyString());
    }
    @Test void staleOriginalEditAndForeignReadAreRejected() {
        var repo=mock(ResumeRepository.class);var current=mock(CurrentUserService.class);when(current.getCurrentUserId()).thenReturn(1L);
        var service=new ResumeService(repo,current,mock(UserRepository.class));
        var resume=Resume.builder().id(4L).user(User.builder().id(1L).build()).title("Original").content("Evidence").revision(2L).build();when(repo.findById(4L)).thenReturn(Optional.of(resume));
        var request=new ResumeRequest();request.setTitle("Changed");request.setContent("New");request.setRevision(1L);
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.update(4L,request)).getStatusCode().value());
        assertEquals("Evidence",resume.getContent());verify(repo,never()).saveAndFlush(any());
        resume.setUser(User.builder().id(2L).build());assertEquals(404,assertThrows(ResponseStatusException.class,()->service.getById(4L)).getStatusCode().value());
    }
    @Test void generationPersistsDescriptionAndExactOriginalForSnapshotValidation() {
        var resumes=mock(ResumeService.class);var workspace=mock(WorkspaceService.class);var ai=mock(ResumeAiRanker.class);
        String original="- Other work\n- Managed invoices";
        when(resumes.getById(3L)).thenReturn(new ResumeResponse(3L,"Original",original,true));
        var service=new ResumeDraftService(resumes,workspace,ai,mock(CurrentUserService.class));
        service.generate(3L,new ResumeDraftService.Request("Accounts draft","Accountant needed to manage invoices and bookkeeping records",ResumeDraftService.Method.LOCAL,false));
        verify(workspace).saveGeneratedDraft(argThat(r->r.resumeId()==3L && r.jobId()==null && r.expectedOriginalContent().equals(original) && r.jobDescription().contains("Accountant") && r.content().startsWith("- Managed invoices")),matches("[a-f0-9]{64}"));
        verifyNoInteractions(ai);
    }
    @Test void unchangedLocalResultDoesNotSaveADuplicateDraft(){
        var resumes=mock(ResumeService.class);var workspace=mock(WorkspaceService.class);var ai=mock(ResumeAiRanker.class);
        when(resumes.getById(3L)).thenReturn(new ResumeResponse(3L,"Original","- Developed Java services",true));
        var service=new ResumeDraftService(resumes,workspace,ai,mock(CurrentUserService.class));
        assertEquals(422,assertThrows(ResponseStatusException.class,()->service.generate(3L,new ResumeDraftService.Request("Draft","Requirements: Develop Java services.",ResumeDraftService.Method.LOCAL,false))).getStatusCode().value());
        verify(workspace,never()).saveGeneratedDraft(any(),anyString());
        verifyNoInteractions(ai);
    }
    @Test void aiCannotSaveLocalOnlyCleanupWhenNoReviewedRewriteSurvives(){
        var resumes=mock(ResumeService.class);var workspace=mock(WorkspaceService.class);var ai=mock(ResumeAiRanker.class);var current=mock(CurrentUserService.class);
        when(current.getCurrentUserId()).thenReturn(1L);when(ai.available()).thenReturn(true);
        when(resumes.getById(3L)).thenReturn(new ResumeResponse(3L,"Original","- Created Java services",true));
        when(ai.improve(anyString(),anyString())).thenReturn(new ResumeRevision.Plan(List.of(0),List.of(new ResumeRevision.Edit(0,"- Developed Java services",List.of(0)))));
        var service=new ResumeDraftService(resumes,workspace,ai,current);
        assertEquals(422,assertThrows(ResponseStatusException.class,()->service.generate(3L,new ResumeDraftService.Request("Draft","Requirements: Develop Java services.",ResumeDraftService.Method.AI,true))).getStatusCode().value());
        verify(workspace,never()).saveGeneratedDraft(any(),anyString());
    }

    @Test void repeatingAnAiRequestReturnsTheSavedDraftWithoutCallingTheProvider() {
        var resumes=mock(ResumeService.class);
        var workspace=mock(WorkspaceService.class);
        var ai=mock(ResumeAiRanker.class);
        var draft=mock(WorkspaceService.ItemResponse.class);
        when(resumes.getById(3L)).thenReturn(new ResumeResponse(3L,"Original","- Created Java services",true));
        when(workspace.generatedDraft(anyString())).thenReturn(Optional.of(draft));
        var service=new ResumeDraftService(resumes,workspace,ai,mock(CurrentUserService.class));
        var request=new ResumeDraftService.Request("Draft","Requirements: Develop Java services.",ResumeDraftService.Method.AI,true);
        assertSame(draft, service.generate(3L,request).draft());
        verifyNoInteractions(ai);
        verify(workspace,never()).saveGeneratedDraft(any(),anyString());
    }

}
