package com.jobassistant.security;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import static org.junit.jupiter.api.Assertions.*;
class ApiResourceLimitFilterTest {
    @Test void renewalAndPublicCapabilitiesHaveIndependentAllowances()throws Exception{
        var store=org.mockito.Mockito.mock(DistributedRequestLimiter.class);
        org.mockito.Mockito.when(store.admit(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyInt())).thenReturn(new DistributedRequestLimiter.Decision(true,true,1));
        var filter=new ApiResourceLimitFilter(store);
        filter.doFilter(new MockHttpServletRequest("POST","/api/v1/auth/refresh"),new MockHttpServletResponse(),new MockFilterChain());
        filter.doFilter(new MockHttpServletRequest("GET","/api/v1/auth/capabilities"),new MockHttpServletResponse(),new MockFilterChain());
        org.mockito.Mockito.verify(store).admit(org.mockito.ArgumentMatchers.startsWith("renewal:"),org.mockito.ArgumentMatchers.eq(120));
        org.mockito.Mockito.verify(store).admit(org.mockito.ArgumentMatchers.startsWith("read:"),org.mockito.ArgumentMatchers.eq(180));
    }
    @Test void documentImportAndArchiveExportUseTheExpensiveAllowance()throws Exception{
        var store=org.mockito.Mockito.mock(DistributedRequestLimiter.class);
        org.mockito.Mockito.when(store.admit(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyInt())).thenReturn(new DistributedRequestLimiter.Decision(true,true,1));
        var filter=new ApiResourceLimitFilter(store);
        filter.doFilter(new MockHttpServletRequest("POST","/api/v1/resumes/extract"),new MockHttpServletResponse(),new MockFilterChain());
        filter.doFilter(new MockHttpServletRequest("GET","/api/v1/account/export"),new MockHttpServletResponse(),new MockFilterChain());
        filter.doFilter(new MockHttpServletRequest("POST","/api/v1/job-sources/refresh/start"),new MockHttpServletResponse(),new MockFilterChain());
        org.mockito.Mockito.verify(store,org.mockito.Mockito.times(3)).admit(org.mockito.ArgumentMatchers.startsWith("expensive:"),org.mockito.ArgumentMatchers.eq(6));
    }
    @Test void unavailableSharedStoreBlocksMutationsButAllowsBoundedReadsAndRevocation()throws Exception{
        var store=org.mockito.Mockito.mock(DistributedRequestLimiter.class);
        org.mockito.Mockito.when(store.admit(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyInt())).thenReturn(new DistributedRequestLimiter.Decision(false,false,5));
        var filter=new ApiResourceLimitFilter(store);
        var write=new MockHttpServletResponse();var blocked=new MockFilterChain();filter.doFilter(new MockHttpServletRequest("POST","/api/v1/account/password"),write,blocked);
        assertEquals(503,write.getStatus());assertNull(blocked.getRequest());
        for(String path:new String[]{"/api/v1/jobs/search","/api/v1/auth/logout","/api/v1/auth/logout-all"}){
            var response=new MockHttpServletResponse();var chain=new MockFilterChain();filter.doFilter(new MockHttpServletRequest(path.contains("logout")?"POST":"GET",path),response,chain);assertNotNull(chain.getRequest());
        }
    }
    @Test void sharedDenialReturnsItsRetryWindowBeforeControllerWork()throws Exception{
        var store=org.mockito.Mockito.mock(DistributedRequestLimiter.class);
        org.mockito.Mockito.when(store.admit(org.mockito.ArgumentMatchers.anyString(),org.mockito.ArgumentMatchers.anyInt())).thenReturn(new DistributedRequestLimiter.Decision(true,false,17));
        var response=new MockHttpServletResponse();var chain=new MockFilterChain();new ApiResourceLimitFilter(store).doFilter(new MockHttpServletRequest("POST","/api/v1/auth/login"),response,chain);
        assertEquals(429,response.getStatus());assertEquals("17",response.getHeader("Retry-After"));assertNull(chain.getRequest());
    }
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
