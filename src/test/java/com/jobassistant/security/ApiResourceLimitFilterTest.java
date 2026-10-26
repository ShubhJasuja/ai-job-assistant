package com.jobassistant.security;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.junit.jupiter.api.Assertions.*;
class ApiResourceLimitFilterTest {
    @Test void limitsRequestsAndExpiresWindows() {
        var filter=new ApiResourceLimitFilter();
        assertTrue(filter.admit("user",2,0));assertTrue(filter.admit("user",2,1));assertFalse(filter.admit("user",2,2));
        assertTrue(filter.admit("other",2,2));assertTrue(filter.admit("user",2,60000));
    }
    @Test void rejectsOversizedQueriesBeforeControllerWork() throws Exception {
        var request=new MockHttpServletRequest("GET","/api/v1/jobs/search");request.addParameter("keyword","x".repeat(201));
        var response=new MockHttpServletResponse();var chain=new MockFilterChain();
        new ApiResourceLimitFilter().doFilter(request,response,chain);
        assertEquals(400,response.getStatus());assertNull(chain.getRequest());
    }
}
