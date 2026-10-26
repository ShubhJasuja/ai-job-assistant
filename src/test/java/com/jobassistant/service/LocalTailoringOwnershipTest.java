package com.jobassistant.service;
import com.jobassistant.ai.AIProvider;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class LocalTailoringOwnershipTest {
 @Test void worksWithAiDisabledAndRejectsForeignResume(){var ai=mock(AIProvider.class);var resumes=mock(ResumeRepository.class);var jobs=mock(JobRepository.class);var current=mock(CurrentUserService.class);var service=new ResumeTailoringService(ai,resumes,jobs,current);when(current.getCurrentUserId()).thenReturn(1L);var resume=Resume.builder().user(User.builder().id(1L).build()).content("- Java services").build();when(resumes.findById(2L)).thenReturn(Optional.of(resume));when(jobs.findById(3L)).thenReturn(Optional.of(Job.builder().title("Engineer").isActive(true).build()));assertEquals("- Java services",service.tailorLocally(2L,3L).getTailoredResume());verifyNoInteractions(ai);when(current.getCurrentUserId()).thenReturn(9L);assertThrows(ResponseStatusException.class,()->service.tailorLocally(2L,3L));}
}
