package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.*;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

/** Internal stateless renderer. It starts no Spring context, database client or public application API. */
public final class ResumePdfWorker {
    private final ObjectMapper json=new ObjectMapper();
    private final String secret;
    private final Semaphore capacity=new Semaphore(2);
    private final Map<String,Long> nonces=new HashMap<>();
    ResumePdfWorker(String secret){ResumePdfWorkerProtocol.key(secret);this.secret=secret;json.getFactory().setStreamReadConstraints(com.fasterxml.jackson.core.StreamReadConstraints.builder().maxNestingDepth(8).maxStringLength(200000).build());}
    public static void main()throws Exception{
        var worker=new ResumePdfWorker(System.getenv("RESUME_PDF_WORKER_SECRET"));selfCheck();
        int port=Integer.parseInt(Objects.toString(System.getenv("RESUME_PDF_WORKER_PORT"),"8091"));if(port<1||port>65535)throw new IllegalArgumentException("Invalid private PDF worker port.");
        System.setProperty("jdk.httpserver.maxConnections","16");System.setProperty("sun.net.httpserver.maxReqHeaders","24");System.setProperty("sun.net.httpserver.maxReqHeaderSize","8192");System.setProperty("sun.net.httpserver.maxReqTime","10000");System.setProperty("sun.net.httpserver.maxRspTime","100000");
        var server=HttpServer.create(new InetSocketAddress(port),8);var executor=new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),new ThreadPoolExecutor.AbortPolicy());server.setExecutor(executor);server.createContext("/",worker::handle);Runtime.getRuntime().addShutdownHook(new Thread(()->{server.stop(1);executor.shutdownNow();}));server.start();System.out.println("Isolated PDF worker ready; no database or application credentials are loaded.");
    }
    private synchronized boolean nonce(String value,long now){nonces.entrySet().removeIf(entry->entry.getValue()<now-240);if(nonces.containsKey(value)||nonces.size()>=512)return false;nonces.put(value,now);return true;}
    void handle(HttpExchange exchange)throws IOException{
        String path=exchange.getRequestURI().getRawPath(),time=exchange.getRequestHeaders().getFirst("X-Pdf-Time"),nonce=exchange.getRequestHeaders().getFirst("X-Pdf-Nonce"),hash=exchange.getRequestHeaders().getFirst("X-Pdf-Hash");boolean authenticated=false,acquired=false;
        try{
            if(path.equals("/health")&&exchange.getRequestMethod().equals("GET")){send(exchange,200,json.writeValueAsBytes(Map.of("status","UP")),null,null);return;}
            if(!path.equals("/render")||!exchange.getRequestMethod().equals("POST")||exchange.getRequestURI().getRawQuery()!=null){send(exchange,404,json.writeValueAsBytes(Map.of("message","Not found.")),null,null);return;}
            long now=Instant.now().getEpochSecond(),timestamp;try{timestamp=Long.parseLong(time);}catch(Exception invalid){timestamp=0;}
            if(timestamp<now-120||timestamp>now+120||nonce==null||!nonce.matches("[a-f0-9-]{36}")||hash==null||!hash.matches("[a-f0-9]{64}")||!ResumePdfWorkerProtocol.same(ResumePdfWorkerProtocol.sign(secret,"POST",path,time,nonce,hash),exchange.getRequestHeaders().getFirst("X-Pdf-Signature"))||!nonce(nonce,now)){send(exchange,403,json.writeValueAsBytes(Map.of("message","PDF worker authentication failed.")),null,null);return;}
            authenticated=true;if(!capacity.tryAcquire()){send(exchange,429,json.writeValueAsBytes(Map.of("message","PDF compilation is busy. Retry shortly.")),time,nonce);return;}acquired=true;
            byte[] body=exchange.getRequestBody().readNBytes(3_000_001);if(body.length>3_000_000||!ResumePdfWorkerProtocol.same(hash,ResumePdfWorkerProtocol.hash(body)))throw new IllegalArgumentException("Invalid PDF worker input.");
            var input=json.readValue(body,ResumePdfWorkerProtocol.Input.class);ResumePdfWorkerProtocol.checked(input);
            byte[] original=IsolatedTexCompiler.compile(input.originalSource()),tailored=input.originalSource().equals(input.tailoredSource())?original:IsolatedTexCompiler.compile(input.tailoredSource());
            var checked=ResumePdfService.validate(original,tailored,input.intended());if(checked.text().length()>1_000_000)throw new IllegalArgumentException("PDF text exceeds the export limit.");
            byte[] output=json.writeValueAsBytes(checked);if(output.length>12_000_000)throw new IllegalArgumentException("PDF output exceeds the export limit.");send(exchange,200,output,time,nonce);
        }catch(Exception failure){int status=failure instanceof ResponseStatusException known?known.getStatusCode().value():failure instanceof IllegalArgumentException||failure instanceof com.fasterxml.jackson.core.JsonProcessingException?422:503;String message=failure instanceof ResponseStatusException known?known.getReason():status==422?"The saved source or compiler output is invalid or exceeds the document limits.":"The isolated PDF worker could not finish. Retry with your saved source.";send(exchange,status,json.writeValueAsBytes(Map.of("message",Objects.toString(message,"PDF export failed."))),authenticated?time:null,authenticated?nonce:null);}
        finally{if(acquired)capacity.release();exchange.close();}
    }
    private void send(HttpExchange exchange,int status,byte[] body,String time,String nonce)throws IOException{
        exchange.getResponseHeaders().set("Content-Type","application/json");exchange.getResponseHeaders().set("Cache-Control","no-store");exchange.getResponseHeaders().set("Connection","close");if(time!=null)exchange.getResponseHeaders().set("X-Pdf-Signature",ResumePdfWorkerProtocol.sign(secret,"RESPONSE","/render",time,nonce,ResumePdfWorkerProtocol.hash(body)));exchange.sendResponseHeaders(status,body.length);exchange.getResponseBody().write(body);
    }
    public static void selfCheck()throws Exception{
        if(!System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("linux"))throw new IllegalStateException("The isolated PDF worker requires the supported Linux sandbox host.");
        if(IsolatedTexCompiler.run(List.of("/usr/bin/id","-u"),5).output().trim().equals("0"))throw new IllegalStateException("PDF worker must run as a non-root user.");
        if(IsolatedTexCompiler.run(List.of("/usr/sbin/chroot","/","/bin/true"),5).exit()==0)throw new IllegalStateException("The outer worker unexpectedly has chroot capability.");
        Path work=Files.createTempDirectory("pathwise-pdf-");
        try(var listener=new java.net.ServerSocket(0,1,java.net.InetAddress.getByName("127.0.0.1"))){
            try(var positive=new java.net.Socket("127.0.0.1",listener.getLocalPort());var accepted=listener.accept()){if(!positive.isConnected()||!accepted.isConnected())throw new IllegalStateException("Network control listener did not start.");}
            String script="""
                test ! -e /app/app.jar && test ! -e /var/run/docker.sock || exit 71
                test -z "${RESUME_PDF_WORKER_SECRET+x}" && test -z "${DB_PASSWORD+x}" || exit 72
                grep -Eq '^CapEff:[[:space:]]+0+$' /proc/self/status || exit 73
                ! touch /usr/share/pathwise-pdf-write-probe || exit 74
                printf sandbox-ready
                """;
            var result=IsolatedTexCompiler.run(IsolatedTexCompiler.sandbox(work,List.of("/bin/sh","-c",script)),10);
            if(result.exit()!=0||!result.output().contains("sandbox-ready")){
                String check=switch(result.exit()){
                    case 71 -> "private filesystem";
                    case 72 -> "cleared environment";
                    case 73 -> "zero effective capabilities";
                    case 74 -> "read-only runtime";
                    default -> "sandbox launch (check the host user namespace, seccomp and AppArmor settings)";
                };
                throw new IllegalStateException("PDF worker preflight failed: "+check+".");
            }
            var network=IsolatedTexCompiler.run(IsolatedTexCompiler.sandbox(work,List.of("/bin/bash","-c",
                "if (exec 3<>/dev/tcp/127.0.0.1/\"$1\") 2>/dev/null; then exit 75; fi; printf network-isolated",
                "probe",Integer.toString(listener.getLocalPort()))),5);
            if(network.exit()==75)throw new IllegalStateException("The compiler can reach its parent network.");
            if(network.exit()!=0||!network.output().contains("network-isolated"))throw new IllegalStateException("PDF network isolation preflight did not execute.");
            long started=System.nanoTime();try{IsolatedTexCompiler.run(IsolatedTexCompiler.sandbox(work,List.of("/bin/sh","-c","sleep 30")),1);throw new IllegalStateException("Compiler timeout did not stop the process.");}catch(ResponseStatusException timeout){if(timeout.getStatusCode().value()!=504||TimeUnit.NANOSECONDS.toSeconds(System.nanoTime()-started)>7)throw new IllegalStateException("Compiler timeout cleanup failed.");}
            Path link=work.resolve("unsafe-output.pdf");Files.createSymbolicLink(link,Path.of("/proc/self/environ"));try{IsolatedTexCompiler.read(link,8000000);throw new IllegalStateException("Compiler output followed an unsafe link.");}catch(IOException expected){Files.delete(link);}
        }finally{IsolatedTexCompiler.remove(work);}
        System.out.println("PDF sandbox passed: outer privilege denial, private filesystem, cleared environment, read-only runtime, zero child capabilities, isolated network and output-link rejection.");
    }
}
