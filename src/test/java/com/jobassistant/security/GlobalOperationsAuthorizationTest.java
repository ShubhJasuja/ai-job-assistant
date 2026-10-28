package com.jobassistant.security;
import com.jobassistant.controller.JobSourceController;
import com.jobassistant.repository.UserRepository;
import com.jobassistant.service.JobRefreshService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;

@WebMvcTest(JobSourceController.class)
@Import({SecurityConfig.class,JwtAuthenticationFilter.class})
class GlobalOperationsAuthorizationTest {
    @MockBean private com.jobassistant.service.AuthSessionService authSessions;
    @Autowired MockMvc mvc;
    @MockBean JwtService jwt;
    @MockBean UserRepository users;
    @MockBean JobRefreshService refresh;
    @Test @WithMockUser(authorities="USER") void ordinaryUsersCannotMutateSharedData() throws Exception {
        for(String path:new String[]{"/api/v1/jobs","/api/v1/job-sources/refresh","/api/v1/matches/recalc"})
            mvc.perform(post(path)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("This action requires administrator permission."))
                .andExpect(result -> org.junit.jupiter.api.Assertions.assertNull(result.getResponse().getErrorMessage(),"Do not invoke servlet sendError and redispatch authentication"));
        mvc.perform(put("/api/v1/jobs/1")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/jobs/1")).andExpect(status().isForbidden());
        verifyNoInteractions(refresh);
    }
    @Test @WithMockUser(authorities={"USER","ADMIN"}) void administratorCanRefresh() throws Exception {
        mvc.perform(post("/api/v1/job-sources/refresh")).andExpect(status().isOk());verify(refresh).refresh();
    }
    @Test void anonymousCannotRefresh() throws Exception {
        mvc.perform(post("/api/v1/job-sources/refresh")).andExpect(status().isUnauthorized());
    }
}
