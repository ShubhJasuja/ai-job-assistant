package com.jobassistant.service.assistance;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(classes=ApplicationExecutionWorkerConfiguration.class,webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={"spring.datasource.url=jdbc:h2:mem:isolated_execution_role;DB_CLOSE_DELAY=-1;MODE=PostgreSQL","spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.hibernate.ddl-auto=create-drop","spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect","spring.flyway.enabled=false","application-assistance.enabled=false","application-assistance.execute-tasks=false","application-assistance.chromium-sandbox=false"})
@ActiveProfiles({"test","application-worker"})
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class ApplicationExecutionWorkerConfigurationTest {
    @Autowired ApplicationContext context;@Autowired ApplicationAssistanceProperties properties;
    @Test void executionRoleHasNoWebEndpointsAndRequiresSandbox(){assertThat(context.containsBean("dispatcherServlet")).isFalse();assertThat(context.containsBean("applicationPreparationController")).isFalse();assertThat(context.containsBean("authController")).isFalse();assertThat(context.containsBean("greenhouseJobSource")).isFalse();assertThat(properties.isExecuteTasks()).isTrue();assertThat(properties.isChromiumSandbox()).isTrue();assertThat(properties.isEnabled()).isFalse();}
}
