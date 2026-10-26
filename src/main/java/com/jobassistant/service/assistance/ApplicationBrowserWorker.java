package com.jobassistant.service.assistance;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

/** Dedicated short-lived child entry point; no HTTP server or credentials in command arguments. */
public final class ApplicationBrowserWorker {
    public record Request(ApplicationAssistanceProperties.Target target,ReviewedApplication application,boolean fixture) {}
    private ApplicationBrowserWorker(){}
    public static void run(){
        var json=new ObjectMapper().findAndRegisterModules();
        try {
            byte[] bytes=System.in.readNBytes(16_000_001);if(bytes.length>16_000_000)throw new IllegalArgumentException();
            var request=json.readValue(bytes,Request.class);
            var target=new ApplicationAdapterRegistry.Target(request.target(),new SafeEmployerHttp(request.target().getOrigin(),request.target().getPathPrefix(),request.fixture()));
            try(var browser=new PermittedFormBrowser(target,request.application())){
                var report=browser.prepare(event->write(json,Map.of("event",event)),page->{});
                write(json,Map.of("report",report));
            }
        }catch(Throwable failure){write(json,Map.of("report",new FormPreparation("FAILED","The isolated browser could not prepare this permitted form. No submit control was activated.",java.util.List.of(),java.util.List.of("Browser preparation failed"),null,null,0)));}
    }
    private static void write(ObjectMapper json,Object value){try{System.out.write("PATHWISE-WORKER ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));System.out.write(json.writeValueAsBytes(value));System.out.write('\n');System.out.flush();}catch(Exception e){throw new IllegalStateException("Worker output unavailable");}}
}
