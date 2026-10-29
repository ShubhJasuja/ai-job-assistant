package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkspaceServiceTest {
    WorkspaceItemRepository items = mock(WorkspaceItemRepository.class);
    CurrentUserService current = mock(CurrentUserService.class);
    ResumeRepository resumes = mock(ResumeRepository.class);
    WorkspaceService service = new WorkspaceService(items,current,resumes,mock(JobRepository.class),mock(CandidateProfileRepository.class));
    User user = User.builder().id(1L).build();
    WorkspaceItem item;
    @BeforeEach void setup() {
        when(current.getCurrentUserId()).thenReturn(1L);
        when(current.getCurrentUser()).thenReturn(user);
        item = new WorkspaceItem(); item.setId(9L); item.setUser(user);
        item.setKind(WorkspaceItem.Kind.COVER_LETTER); item.setTitle("Letter"); item.setContent("Reviewed content");
        when(items.findByIdAndUserId(9L,1L)).thenReturn(Optional.of(item));
        when(items.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }
    @Test void approvalRequiresExactContent() {
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.approve(9L,"Stale")).getStatusCode().value());
        assertFalse(item.isReviewed());
        assertTrue(service.approve(9L,"Reviewed content").reviewed());
    }
    @Test void editingInvalidatesApproval() {
        item.setReviewed(true);
        assertFalse(service.save(9L,new WorkspaceService.ItemRequest(WorkspaceItem.Kind.COVER_LETTER,"Letter","New content",null,null,null)).reviewed());
    }
    @Test void foreignDocumentsCannotBeModifiedOrApproved() {
        assertThrows(ResponseStatusException.class,()->service.approve(10L,"content"));
        assertThrows(ResponseStatusException.class,()->service.delete(10L));
        verify(items,never()).delete(any());
    }
    @Test void stalePracticeWritesCannotReplaceAnotherSessionsAnswer(){
        item.setKind(WorkspaceItem.Kind.INTERVIEW);item.setRevision(2L);
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.save(9L,new WorkspaceService.ItemRequest(WorkspaceItem.Kind.INTERVIEW,"Question","Stale answer",null,null,null,null,null,1L))).getStatusCode().value());
        assertEquals("Reviewed content",item.getContent());verify(items,never()).saveAndFlush(any());
        assertEquals("Current answer",service.save(9L,new WorkspaceService.ItemRequest(WorkspaceItem.Kind.INTERVIEW,"Question","Current answer",null,null,null,null,null,2L)).content());
    }
    @Test void foreignResumeCannotBeLinked() {
        when(resumes.findById(2L)).thenReturn(Optional.of(Resume.builder().user(User.builder().id(2L).build()).build()));
        assertEquals(404,assertThrows(ResponseStatusException.class,()->service.save(null,new WorkspaceService.ItemRequest(WorkspaceItem.Kind.RESUME_VERSION,"Version","Content",null,2L,null))).getStatusCode().value());
        verify(items,never()).saveAndFlush(any());
    }

    @Test void versionCapturesOriginalResumeSnapshot() {
        Resume base=Resume.builder().id(2L).user(user).content("Original evidence").build();
        when(resumes.findById(2L)).thenReturn(Optional.of(base));
        var saved=service.save(null,new WorkspaceService.ItemRequest(WorkspaceItem.Kind.RESUME_VERSION,"Version","Tailored",null,2L,null));
        base.setContent("Changed later");
        assertEquals("Original evidence",saved.originalContent());
    }
}
