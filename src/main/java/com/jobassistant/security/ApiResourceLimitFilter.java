package com.jobassistant.security;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;
import java.io.IOException;
import java.util.*;

/** Shared production counters, with a bounded local read fallback during a store outage. */
public class ApiResourceLimitFilter extends OncePerRequestFilter {
    private record Window(long start, int count) {}
    private final Map<String,Window> windows=new HashMap<>();
    private final DistributedRequestLimiter distributed;
    public ApiResourceLimitFilter(){this(null);}
    public ApiResourceLimitFilter(DistributedRequestLimiter distributed){this.distributed=distributed;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws IOException,ServletException {
        String path=request.getRequestURI();
        if (!path.startsWith("/api/") || "OPTIONS".equals(request.getMethod())) { chain.doFilter(request,response);return; }
        if (request.getContentLengthLong()>2_000_000) { reject(response,413,"Request exceeds 2 MB.");return; }
        if (request.getQueryString()!=null && request.getQueryString().length()>2000) {reject(response,400,"Query is too long.");return;}
        if ("GET".equals(request.getMethod())) for (var values:request.getParameterMap().values()) {
            if(values.length>1 || Arrays.stream(values).anyMatch(v->v.length()>200)) {reject(response,400,"Query values must be single values of at most 200 characters.");return;}
        }
        boolean expensive=path.endsWith("/pdf")||path.endsWith("/docx")||path.endsWith("/extract")||path.endsWith("/import")||path.endsWith("/export")||(path.equals("/api/v1/browser-autofill/package")||path.equals("/api/v1/browser-autofill/details"))||path.endsWith("/tailor")||path.contains("/recalc")||path.endsWith("/refresh")||path.equals("/api/v1/job-sources/refresh/start")||path.startsWith("/api/v1/application-assistance")&&!"GET".equals(request.getMethod());
        boolean logout=path.equals("/api/v1/auth/logout")||path.equals("/api/v1/auth/logout-all");
        boolean renewal=path.equals("/api/v1/auth/refresh");
        boolean read="GET".equals(request.getMethod())||"HEAD".equals(request.getMethod());
        String category=logout?"logout":renewal?"renewal":!read&&(path.startsWith("/api/v1/auth/")||path.startsWith("/api/v1/account/"))?"auth":expensive?"expensive":read?"read":"write";
        var auth=SecurityContextHolder.getContext().getAuthentication();
        String identity=auth!=null&&auth.isAuthenticated()&&!(auth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)?"user:"+auth.getName():"ip:"+request.getRemoteAddr();
        int limit=category.equals("auth")||logout?20:renewal?120:category.equals("expensive")?6:category.equals("read")?180:60;
        if(distributed!=null){
            var decision=distributed.admit(category+":"+identity,limit);
            if(decision.available()){
                if(!decision.allowed()){response.setHeader("Retry-After",String.valueOf(decision.retryAfterSeconds()));reject(response,429,"Request limit reached. Retry shortly.");return;}
                chain.doFilter(request,response);return;
            }
            if(!category.equals("read")&&!logout){response.setHeader("Retry-After","5");reject(response,503,"This service is temporarily unavailable. Please retry shortly.");return;}
        }
        if(!admit(category+":"+identity,limit,System.currentTimeMillis())) {response.setHeader("Retry-After","60");reject(response,429,"Request limit reached. Retry in a minute.");return;}
        chain.doFilter(request,response);
    }
    synchronized boolean admit(String key,int limit,long now) {
        windows.entrySet().removeIf(e->now-e.getValue().start()>=60000);
        Window previous=windows.get(key);
        if(previous==null && windows.size()>=10000)return false;
        if(previous!=null && previous.count()>=limit)return false;
        windows.put(key,new Window(previous==null?now:previous.start(),previous==null?1:previous.count()+1));return true;
    }
    private void reject(HttpServletResponse response,int status,String message)throws IOException {
        response.setStatus(status);response.setContentType("application/json");response.getWriter().write("{\"message\":\""+message+"\"}");
    }
}
