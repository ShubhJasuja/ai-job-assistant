package com.jobassistant.security;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProductionConfigurationGuardTest {
    private final String strong="0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    @Test void productionRejectsTheLocalDockerCompiler(){var guard=new ProductionConfigurationGuard(strong,"https://pathwise.example",true);org.springframework.test.util.ReflectionTestUtils.setField(guard,"localCompiler",true);assertThrows(IllegalStateException.class,guard::compilerIsolation);}
    @Test void productionCannotDisableSecureSessionCookies(){assertThrows(IllegalStateException.class,()->new ProductionConfigurationGuard(strong,"https://pathwise.example",false));assertDoesNotThrow(()->new ProductionConfigurationGuard(strong,"https://pathwise.example",true));}
    @Test void enabledResumeProviderRequiresAConfiguredKey(){
        var guard=new ProductionConfigurationGuard(strong,"https://pathwise.example",true);
        assertDoesNotThrow(guard::providerConfiguration);
        org.springframework.test.util.ReflectionTestUtils.setField(guard,"resumeAi",true);
        assertThrows(IllegalStateException.class,guard::providerConfiguration);
        org.springframework.test.util.ReflectionTestUtils.setField(guard,"resumeAiKey","fixture-key");
        assertDoesNotThrow(guard::providerConfiguration);
    }
    @Test void rejectsMissingPredictableSecretsAndUnsafeOrigins() {
        for(String secret:new String[]{"","change-me-at-least-32-characters-long","x".repeat(64)})
            assertThrows(IllegalStateException.class,()->ProductionConfigurationGuard.validate(secret,"https://pathwise.example"));
        for(String origin:new String[]{"","*","http://pathwise.example","https://pathwise.example/path","https://pathwise.example,"})
            assertThrows(IllegalStateException.class,()->ProductionConfigurationGuard.validate(strong,origin));
        assertDoesNotThrow(()->ProductionConfigurationGuard.validate(strong,"https://pathwise.example"));
    }
}
