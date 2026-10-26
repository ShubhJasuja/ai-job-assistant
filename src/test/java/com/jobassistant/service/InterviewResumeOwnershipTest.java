package com.jobassistant.service;

import com.jobassistant.dto.InterviewPreparationRequest;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class InterviewResumeOwnershipTest {
    @Test
    void cannotAttachAnotherUsersResume() {
        var preparations = mock(InterviewPreparationRepository.class);
        var current = mock(CurrentUserService.class);
        var users = mock(UserRepository.class);
        var resumes = mock(ResumeRepository.class);
        var service = new InterviewPreparationService(preparations, current, users, resumes);
        User owner = User.builder().id(1L).build();
        when(current.getCurrentUserId()).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(owner));
        Resume resume = Resume.builder().id(8L).user(User.builder().id(2L).build()).build();
        when(resumes.findById(8L)).thenReturn(Optional.of(resume));
        var request = new InterviewPreparationRequest();
        request.setResumeId(8L);
        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(preparations);
        resume.setUser(owner);
        when(preparations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(service.create(request)).isNotNull();
        verify(preparations).save(argThat(preparation -> preparation.getResume() == resume));
    }
}
