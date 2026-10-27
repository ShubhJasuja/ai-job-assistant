package com.jobassistant.service.assistance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.JobAssistantApplication;
import org.springframework.stereotype.Component;
import org.springframework.core.env.Environment;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

@Component
public class ApplicationBrowserWorkerClient {
    private final ApplicationAssistanceProperties properties;private final Environment environment;private final ObjectMapper json;
    public ApplicationBrowserWorkerClient(ApplicationAssistanceProperties properties,Environment environment,ObjectMapper json){this.properties=properties;this.environment=environment;this.json=json;}
    public FormPreparation prepare(ApplicationAdapterRegistry.Target target,ReviewedApplication application,Consumer<String> progress,BooleanSupplier cancelled){
        return execute(target,application,"FILL",null,null,progress,cancelled).prepared();
    }
    public ReviewedApplication.Result submit(ApplicationAdapterRegistry.Target target,ReviewedApplication application,String schemaHash,String attempt,Consumer<String> progress,BooleanSupplier cancelled){
        return execute(target,application,"SUBMIT",schemaHash,attempt,progress,cancelled).submission();
    }
    private record Output(FormPreparation prepared,ReviewedApplication.Result submission){}
    private Output execute(ApplicationAdapterRegistry.Target target,ReviewedApplication application,String action,String schemaHash,String attempt,Consumer<String> progress,BooleanSupplier cancelled){
        if(!properties.isBrowserWorkerEnabled())return failure("FAILED","The isolated browser worker is disabled. Complete this application manually.");
        Process process=null;Path arguments=null;ExecutorService reader=Executors.newVirtualThreadPerTaskExecutor();
        try{
            String java=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString();
            var source=new org.springframework.boot.system.ApplicationHome(JobAssistantApplication.class).getSource();
            String command="-Xmx256m\n";
            if(source!=null&&source.isFile()&&source.getName().endsWith(".jar"))command+="-jar\n"+quote(source.getAbsolutePath())+"\n";
            else command+="-cp\n"+quote(System.getProperty("surefire.test.class.path",System.getProperty("java.class.path")))+"\ncom.jobassistant.JobAssistantApplication\n";
            command+="--application-browser-worker\n";arguments=Files.createTempFile("pathwise-worker-",".args");Files.writeString(arguments,command,StandardCharsets.UTF_8);
            ProcessBuilder builder=new ProcessBuilder(java,"@"+arguments).redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.environment().keySet().removeIf(key->!Set.of("PATH","SYSTEMROOT","WINDIR","TEMP","TMP","HOME","USERPROFILE","LOCALAPPDATA","PLAYWRIGHT_BROWSERS_PATH","PLAYWRIGHT_DRIVER_DIR","XDG_CONFIG_HOME","XDG_CACHE_HOME").contains(key.toUpperCase(Locale.ROOT)));
            process=builder.start();final Process child=process;
            Future<Output> result=reader.submit(()->{
                FormPreparation report=null;ReviewedApplication.Result submission=null;int total=0;var line=new java.io.ByteArrayOutputStream();
                try(var input=child.getInputStream()){
                    for(int next;(next=input.read())!=-1;){if(++total>2_000_000)throw new IllegalStateException("Worker response exceeds limit");if(next!='\n'){line.write(next);continue;}
                        byte[] data=line.toByteArray();line.reset();byte[] prefix="PATHWISE-WORKER ".getBytes(StandardCharsets.US_ASCII);if(data.length<prefix.length||!Arrays.equals(prefix,Arrays.copyOf(data,prefix.length)))continue;
                        var node=json.readTree(Arrays.copyOfRange(data,prefix.length,data.length));if(node.has("event")){String event=node.path("event").asText();if(Set.of("OPENING_FORM","DETECTING_FIELDS","FILLING_DETAILS","SUBMITTING").contains(event))progress.accept(event);}if(node.has("report"))report=json.treeToValue(node.get("report"),FormPreparation.class);if(node.has("result"))submission=json.treeToValue(node.get("result"),ReviewedApplication.Result.class);
                    }
                }
                if(action.equals("FILL")&&report==null||action.equals("SUBMIT")&&submission==null)throw new IllegalStateException("Worker ended without a verified result");return new Output(report,submission);
            });
            boolean fixture=environment.matchesProfiles("test")&&!environment.matchesProfiles("prod");
            Future<?> input=reader.submit(()->{try(var output=child.getOutputStream()){json.writeValue(output,new ApplicationBrowserWorker.Request(target.config(),application,fixture,action,schemaHash,attempt,properties.isChromiumSandbox()));}catch(Exception e){throw new IllegalStateException("Worker input unavailable");}});
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(Math.max(5,Math.min(120,properties.getWorkerTimeoutSeconds())));
            while(!process.waitFor(250,TimeUnit.MILLISECONDS)){if(cancelled.getAsBoolean())throw new CancellationException();if(System.nanoTime()>deadline)throw new TimeoutException();}
            if(cancelled.getAsBoolean())throw new CancellationException();
            input.get(1,TimeUnit.SECONDS);return result.get(3,TimeUnit.SECONDS);
        }catch(CancellationException e){return failure(action.equals("SUBMIT")?"UNCERTAIN":"CANCELLED",action.equals("SUBMIT")?"The worker stopped without confirmation. Automatic retry is disabled.":"Browser preparation cancelled. No final submission occurred.");}
        catch(Exception e){Throwable reason=e;while(reason.getCause()!=null)reason=reason.getCause();org.slf4j.LoggerFactory.getLogger(getClass()).warn("Application browser worker failed ({})",reason.getClass().getSimpleName());return failure(action.equals("SUBMIT")&&process!=null?"UNCERTAIN":"FAILED",action.equals("SUBMIT")?"The isolated worker did not return a definitive receipt. Automatic retry is disabled.":"Browser preparation failed or exceeded its time limit. No final submit control was activated.");}
        finally{if(process!=null){process.descendants().forEach(p->{try{p.destroyForcibly();}catch(Exception ignored){}});process.destroyForcibly();}reader.shutdownNow();try{if(arguments!=null)Files.deleteIfExists(arguments);}catch(Exception ignored){}}
    }
    private Output failure(String status,String message){return new Output(new FormPreparation(status,message,List.of(),status.equals("CANCELLED")?List.of():List.of(message),null,null,0),new ReviewedApplication.Result(status,null,message));}
    private String quote(String value){return "\""+value.replace("\\","\\\\").replace("\"","\\\"")+"\"";}
}
