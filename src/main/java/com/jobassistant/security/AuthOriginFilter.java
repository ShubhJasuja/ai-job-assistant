package com.jobassistant.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.*;

/** Cookie-auth mutations require a trusted browser origin; bearer-only API clients remain supported. */
public class AuthOriginFilter extends OncePerRequestFilter {
    private final Set<String> origins;
    public AuthOriginFilter(String allowed){origins=new HashSet<>(Arrays.stream(allowed.split(",")).map(String::trim).filter(s->!s.isEmpty()).toList());}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws IOException,ServletException{
        String path=request.getRequestURI();
        if(path.startsWith("/api/v1/auth/")){
            response.setHeader("Cache-Control","no-store");response.setHeader("Pragma","no-cache");
            if(!Set.of("GET","HEAD","OPTIONS").contains(request.getMethod())){
                String origin=request.getHeader("Origin");
                boolean cookieAction=path.endsWith("/refresh")||path.endsWith("/logout");
                boolean unsafe=Collections.list(request.getHeaders("Origin")).size()>1||origin!=null&&!origins.contains(origin)||"cross-site".equals(request.getHeader("Sec-Fetch-Site"))||cookieAction&&origin==null&&!"same-origin".equals(request.getHeader("Sec-Fetch-Site"));
                if(unsafe){response.setStatus(403);response.setContentType("application/json");response.getWriter().write("{\"message\":\"Use your trusted Pathwise website for this action.\"}");return;}
            }
        }
        chain.doFilter(request,response);
    }
}
