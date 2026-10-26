package com.jobassistant.service;

import com.jobassistant.dto.UpdateStatusRequest;
import com.jobassistant.entity.*;
import com.jobassistant.enums.ApplicationStatus;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ApplicationSecurityRegressionTest {
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final ApplicationEventRepository events = mock(ApplicationEventRepository.class);
    private final ApplicationService service = new ApplicationService(applications, events,
            mock(UserRepository.class), mock(JobRepository.class));

    @Test
    void historyIsOnlyAvailableToItsOwner() {
        Application app = Application.builder().id(7L).user(User.builder().id(1L).build()).build();
        when(applications.findById(7L)).thenReturn(Optional.of(app));
        assertThatThrownBy(() -> service.getEventHistory(7L, 2L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(404));
        verifyNoInteractions(events);
        ApplicationEvent event = ApplicationEvent.builder().id(3L).notes("Private note").build();
        when(events.findByApplicationId(eq(7L), any())).thenReturn(new PageImpl<>(List.of(event)));
        assertThat(service.getEventHistory(7L, 1L)).containsExactly(event);
    }

    @Test
    void missingApplicationDoesNotReturnHistory() {
        assertThatThrownBy(() -> service.getEventHistory(99L, 1L)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(events);
    }

    @Test
    void offerCanBeWithdrawnAndRecordsTheTransition() {
        Application app = Application.builder().id(7L).user(User.builder().id(1L).build())
                .status(ApplicationStatus.OFFER).build();
        when(applications.findById(7L)).thenReturn(Optional.of(app));
        when(applications.save(app)).thenReturn(app);
        UpdateStatusRequest request = new UpdateStatusRequest();
        request.setNewStatus(ApplicationStatus.WITHDRAWN);
        assertThat(service.updateStatus(7L, request, 1L).getStatus()).isEqualTo(ApplicationStatus.WITHDRAWN);
        verify(events).save(argThat(event -> event.getFromStatus() == ApplicationStatus.OFFER
                && event.getToStatus() == ApplicationStatus.WITHDRAWN));
        request.setNewStatus(ApplicationStatus.APPLIED);
        assertThatThrownBy(() -> service.updateStatus(7L, request, 1L)).hasMessageContaining("Invalid transition");
    }

    @Test
    void detailsAndEditsAreScopedToOwner() {
        Application app = Application.builder().id(7L).user(User.builder().id(1L).build())
            .job(Job.builder().id(5L).title("Engineer").build()).notes("Private note").status(ApplicationStatus.DISCOVERED).build();
        when(applications.findById(7L)).thenReturn(Optional.of(app));
        var request = new ApplicationService.DetailsRequest("Changed",java.time.LocalDate.now(),"Recruiter","Priority");
        assertThatThrownBy(()->service.getDetails(7L,2L)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->service.updateDetails(7L,2L,request)).isInstanceOf(ResponseStatusException.class);
        verify(applications,never()).save(any());
        assertThat(service.getDetails(7L,1L).getNotes()).isEqualTo("Private note");
        when(applications.save(app)).thenReturn(app);
        assertThat(service.updateDetails(7L,1L,request).getRecruiter()).isEqualTo("Recruiter");
        assertThat(app.getNotes()).isEqualTo("Changed");
        verify(events).save(any());
    }
}
