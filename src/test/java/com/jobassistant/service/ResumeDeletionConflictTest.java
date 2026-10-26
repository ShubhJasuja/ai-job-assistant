package com.jobassistant.service;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class ResumeDeletionConflictTest {
    @Test void referencedOriginalReturnsConflictInsteadOfLeakingDatabaseError() {
        var repo=mock(ResumeRepository.class);var current=mock(CurrentUserService.class);
        when(current.getCurrentUserId()).thenReturn(1L);
        when(repo.findById(3L)).thenReturn(Optional.of(Resume.builder().id(3L).user(User.builder().id(1L).build()).build()));
        doThrow(new org.springframework.dao.DataIntegrityViolationException("private SQL details")).when(repo).flush();
        var service=new ResumeService(repo,current,mock(UserRepository.class));
        var error=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.delete(3L));
        assertEquals(409,error.getStatusCode().value());assertFalse(error.getMessage().contains("SQL"));
    }
}
