package com.jobassistant.service.assistance;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;

/** Dedicated short-lived child entry point; no HTTP server or credentials in command arguments. */
public final class ApplicationBrowserWorker {
    public record Request(ApplicationAssistanceProperties.Target target,ReviewedApplication application,boolean fixture,String action,String schemaHash,String attemptId,boolean sandbox) {}
    private ApplicationBrowserWorker(){}
    public static void selfCheck(){try(var playwright=com.microsoft.playwright.Playwright.create(new com.microsoft.playwright.Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD","1")));var browser=playwright.chromium().launch(new com.microsoft.playwright.BrowserType.LaunchOptions().setHeadless(true).setChromiumSandbox(true).setTimeout(15000));var context=browser.newContext(new com.microsoft.playwright.Browser.NewContextOptions().setJavaScriptEnabled(false))){var page=context.newPage();page.navigate("about:blank");System.out.println("Application browser ready; sandbox enabled; no external navigation performed.");}}
    public static void run(){
        var json=new ObjectMapper().findAndRegisterModules();
        Request request=null;try {
            byte[] bytes=System.in.readNBytes(16_000_001);if(bytes.length>16_000_000)throw new IllegalArgumentException();
            request=json.readValue(bytes,Request.class);
            var target=new ApplicationAdapterRegistry.Target(request.target(),new SafeEmployerHttp(request.target().getOrigin(),request.target().getPathPrefix(),request.fixture()));
            try(var browser=new PermittedFormBrowser(target,request.application(),request.sandbox())){
                if("FILL".equals(request.action()))write(json,Map.of("report",browser.prepare(event->write(json,Map.of("event",event)),page->{})));
                else if("SUBMIT".equals(request.action()))write(json,Map.of("result",browser.submit(request.schemaHash(),request.attemptId(),event->write(json,Map.of("event",event)),page->{})));
                else throw new IllegalArgumentException("Unsupported worker action");
            }
        }catch(Throwable failure){if(request!=null&&"SUBMIT".equals(request.action()))write(json,Map.of("result",new ReviewedApplication.Result("UNCERTAIN",null,"The worker stopped without a definitive receipt. Automatic retry is disabled.")));else write(json,Map.of("report",new FormPreparation("FAILED","The isolated browser could not prepare this permitted form. No submit control was activated.",java.util.List.of(),java.util.List.of("Browser preparation failed"),null,null,0)));}
    }
    private static void write(ObjectMapper json,Object value){try{System.out.write("PATHWISE-WORKER ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));System.out.write(json.writeValueAsBytes(value));System.out.write('\n');System.out.flush();}catch(Exception e){throw new IllegalStateException("Worker output unavailable");}}
}
