package com.jobassistant.security;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.context.ApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.assertj.core.api.Assertions.*;

/** Guard the documented non-applicability of CVE-2026-47884 and CVE-2026-47890. */
@SpringBootTest @ActiveProfiles("test")
class FrameworkExposureTest {
    @Autowired ApplicationContext context;
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @Test void applicationEndpointsDoNotEnableXsltViewsOrStreamViewFragments(){
        assertThat(context.getBeansOfType(org.springframework.web.servlet.view.xslt.XsltView.class)).isEmpty();
        assertThat(context.getBeansOfType(org.springframework.web.servlet.view.xslt.XsltViewResolver.class)).isEmpty();
        for(var method:mappings.getHandlerMethods().values())if(method.getBeanType().getName().startsWith("com.jobassistant.")){
            assertThat(org.springframework.core.annotation.AnnotatedElementUtils.hasAnnotation(method.getBeanType(),org.springframework.web.bind.annotation.RestController.class)).as("%s must remain a response-body API, not implicit view rendering",method).isTrue();
            String result=method.getMethod().getGenericReturnType().getTypeName();assertThat(result).doesNotContain("ModelAndView","FragmentsRendering","SseEmitter","ServerSentEvent","org.springframework.web.servlet.function.RenderingResponse");
        }
    }
}
