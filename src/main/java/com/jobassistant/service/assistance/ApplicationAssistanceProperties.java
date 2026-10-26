package com.jobassistant.service.assistance;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import lombok.Data;
import java.util.*;

@Component @ConfigurationProperties(prefix="application-assistance") @Data
public class ApplicationAssistanceProperties {
    private boolean enabled;
    private boolean browserWorkerEnabled;
    private boolean executeTasks=true;
    private boolean chromiumSandbox;
    private int workerTimeoutSeconds=90;
    private List<Target> targets=new ArrayList<>();
    @Data public static class Target {
        private String id;
        private String source;
        private String sourceJobPrefix="";
        private String origin;
        private String pathPrefix;
        private String mode="DIRECT_APPLY";
        private String authorizationReference;
        @lombok.ToString.Exclude private String bearerToken;
    }
}
