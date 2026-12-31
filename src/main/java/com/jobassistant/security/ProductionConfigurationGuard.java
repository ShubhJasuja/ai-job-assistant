package com.jobassistant.security;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import java.nio.charset.StandardCharsets;
import java.net.URI;

@Component
@Profile("prod")
public class ProductionConfigurationGuard {
    @Value("${resume-pdf.enabled:false}") private boolean localCompiler;
    @Value("${resume-ai.enabled:false}") private boolean resumeAi;
    @Value("${resume-ai.api-key:}") private String resumeAiKey="";
    @jakarta.annotation.PostConstruct void compilerIsolation(){
        if(localCompiler)throw new IllegalStateException("Production PDF export requires the separate isolated worker. Keep the local Docker compiler disabled; never mount its daemon into the web service.");
        providerConfiguration();
    }
    void providerConfiguration(){
        if(resumeAi&&resumeAiKey.isBlank())throw new IllegalStateException("Enabled production resume AI requires GROQ_API_KEY.");
    }
    public ProductionConfigurationGuard(@Value("${jwt.secret:}") String secret,
            @Value("${app.cors.allowed-origins:}") String origins,@Value("${auth.cookie-secure:true}") boolean secureCookie) {
        validate(secret, origins);
        if(!secureCookie)throw new IllegalStateException("Production session cookies require HTTPS and Secure=true.");
    }
    static void validate(String secret, String origins) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 48
                || secret.chars().distinct().count() < 16 || secret.toLowerCase().matches(".*(change.?me|example|your.?secret).*"))
            throw new IllegalStateException("Production requires an independently generated JWT secret of at least 48 bytes.");
        if (origins == null || origins.isBlank()) throw new IllegalStateException("Production requires explicit trusted HTTPS origins.");
        for (String origin : origins.split(",", -1)) {
            URI uri;
            try { uri=URI.create(origin.trim()); } catch (Exception e) { throw new IllegalStateException("Invalid production CORS origin."); }
            if (!"https".equals(uri.getScheme()) || uri.getHost()==null || uri.getUserInfo()!=null
                    || uri.getQuery()!=null || uri.getFragment()!=null || !uri.getPath().isEmpty())
                throw new IllegalStateException("Production CORS origins must be explicit HTTPS origins without paths or wildcards.");
        }
    }
}
