package com.jobassistant.controller;

import com.jobassistant.entity.Application;
import com.jobassistant.entity.ApplicationEvent;
import com.jobassistant.dto.ApplicationResponse;
import com.jobassistant.service.ApplicationService;
import com.jobassistant.service.CurrentUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jobassistant.security.JwtService;

@WebMvcTest(ApplicationController.class)
public class ApplicationControllerTest {

    @MockBean private com.jobassistant.service.AuthSessionService authSessions;
    @Autowired private MockMvc mvc;
    @MockBean private ApplicationService applicationService;
    @MockBean private com.jobassistant.service.ApplicationReportingService reporting;
    @MockBean private CurrentUserService currentUserService;
    @MockBean private JwtService jwtService;

    @Test
    @WithMockUser
    void listApplicationsForCurrentUser() throws Exception {
        when(currentUserService.getCurrentUserId()).thenReturn(1L);
        ApplicationResponse response = new ApplicationResponse();
        response.setId(7L);
        response.setJobTitle("Product Designer");
        when(applicationService.getApplicationsForUser(1L)).thenReturn(List.of(response));

        mvc.perform(get("/api/v1/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].jobTitle").value("Product Designer"));
    }

    @Test
    @WithMockUser
    void createApplication() throws Exception {
        when(currentUserService.getCurrentUserId()).thenReturn(1L);
        Application app = Application.builder().id(1L).job(com.jobassistant.entity.Job.builder().id(10L).build()).status(com.jobassistant.enums.ApplicationStatus.DISCOVERED).build();
        when(applicationService.create(10L, 1L)).thenReturn(app);
        mvc.perform(post("/api/v1/applications").with(csrf()).param("jobId", "10"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void recordsExplicitReportWithoutClientUserIdentity() throws Exception {
        var response = new ApplicationResponse(); response.setSubmissionMethod("USER_REPORTED");
        when(reporting.report(10L, true)).thenReturn(response);
        mvc.perform(post("/api/v1/applications/report-applied").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"jobId\":10,\"confirmed\":true,\"userId\":99}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.submissionMethod").value("USER_REPORTED"))
                .andExpect(jsonPath("$.submissionConfirmed").value(false));
        verify(reporting).report(10L, true);
    }

    @Test
    @WithMockUser
    void reportRequiresJob() throws Exception {
        mvc.perform(post("/api/v1/applications/report-applied").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmed\":true}")).andExpect(status().isBadRequest());
        verifyNoInteractions(reporting);
    }
    @Test @WithMockUser void manualTrackingUsesExplicitOutcomeWithoutAClientOwner() throws Exception {
        var response=new ApplicationResponse();response.setStatus(com.jobassistant.enums.ApplicationStatus.INTERVIEW);
        when(reporting.recordStage(7L,com.jobassistant.enums.ApplicationStatus.INTERVIEW,true)).thenReturn(response);
        mvc.perform(patch("/api/v1/applications/7/tracking-status").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"INTERVIEW\",\"confirmed\":true,\"userId\":999}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(jsonPath("$.status").value("INTERVIEW"));
        verify(reporting).recordStage(7L,com.jobassistant.enums.ApplicationStatus.INTERVIEW,true);
    }

    @Test
    @WithMockUser
    void updateStatus() throws Exception {
        when(currentUserService.getCurrentUserId()).thenReturn(1L);
        Application app = Application.builder().id(2L).job(com.jobassistant.entity.Job.builder().id(10L).build()).status(com.jobassistant.enums.ApplicationStatus.SHORTLISTED).build();
        when(applicationService.updateStatus(eq(2L), any(), eq(1L))).thenReturn(app);
        mvc.perform(put("/api/v1/applications/2/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void getEvents() throws Exception {
        when(currentUserService.getCurrentUserId()).thenReturn(1L);
        ApplicationEvent event = ApplicationEvent.builder().id(9L)
                .toStatus(com.jobassistant.enums.ApplicationStatus.APPLIED).notes("My note")
                .application(Application.builder().id(3L).build()).build();
        when(applicationService.getEventHistory(3L, 1L)).thenReturn(List.of(event));
        mvc.perform(get("/api/v1/applications/3/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(9))
                .andExpect(jsonPath("$[0].notes").value("My note"))
                .andExpect(jsonPath("$[0].toStatus").value("APPLIED"))
                .andExpect(jsonPath("$[0].application").doesNotExist());
    }

    @Test
    @WithMockUser
    void crossUserAccessDeniedViaService() throws Exception {
        when(currentUserService.getCurrentUserId()).thenReturn(99L);
        when(applicationService.getEventHistory(3L, 99L)).thenThrow(
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND));
        mvc.perform(get("/api/v1/applications/3/events"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser
    void applicationDetailsUseAuthenticatedOwner() throws Exception {
        when(currentUserService.getCurrentUserId()).thenReturn(1L);
        ApplicationResponse response = new ApplicationResponse(); response.setId(7L); response.setNotes("Follow up");
        when(applicationService.getDetails(7L,1L)).thenReturn(response);
        mvc.perform(get("/api/v1/applications/7").param("userId","99"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.notes").value("Follow up"));
        verify(applicationService).getDetails(7L,1L);
    }
}
