package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

@Component
public class ResumePdfWorkerClient {
    private final URI origin;private final String secret;private final ObjectMapper json;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();
    public ResumePdfWorkerClient(@Value("${resume-pdf.worker-url:}") String url,@Value("${resume-pdf.worker-secret:}") String secret,ObjectMapper json){this.origin=origin(url);this.secret=secret;this.json=json;if(origin!=null)ResumePdfWorkerProtocol.key(secret);}
    static URI origin(String value){
        if(value==null||value.isBlank())return null;
        try{var uri=URI.create(value);boolean local=Set.of("localhost","127.0.0.1","resume-pdf-worker").contains(Objects.toString(uri.getHost(),""));if(uri.getHost()==null||uri.getUserInfo()!=null||uri.getQuery()!=null||uri.getFragment()!=null||!(uri.getPath().isEmpty()||uri.getPath().equals("/"))||!uri.getScheme().equals("https")&&!(local&&uri.getScheme().equals("http")))throw new IllegalArgumentException();return uri;}
        catch(Exception invalid){throw new IllegalArgumentException("Configure an exact HTTPS PDF worker origin, or the isolated local/compose HTTP worker origin.");}
    }
    public boolean configured(){return origin!=null;}
    public ResumePdfService.CheckedPdf export(String original,String tailored,String intended){
        if(origin==null)throw error(503,"The isolated PDF worker is not configured.");
        var input=new ResumePdfWorkerProtocol.Input(original,tailored,intended);ResumePdfWorkerProtocol.checked(input);
        try{
            byte[] body=json.writeValueAsBytes(input);String time=Long.toString(Instant.now().getEpochSecond()),nonce=UUID.randomUUID().toString(),hash=ResumePdfWorkerProtocol.hash(body);
            var request=HttpRequest.newBuilder(origin.resolve("/render")).timeout(Duration.ofSeconds(95)).header("Content-Type","application/json").header("X-Pdf-Time",time).header("X-Pdf-Nonce",nonce).header("X-Pdf-Hash",hash).header("X-Pdf-Signature",ResumePdfWorkerProtocol.sign(secret,"POST","/render",time,nonce,hash)).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofInputStream());byte[] bytes;
            try(var reader=Executors.newVirtualThreadPerTaskExecutor()){
                var bodyRead=reader.submit(()->response.body().readNBytes(12_000_001));
                try{bytes=bodyRead.get(10,TimeUnit.SECONDS);}finally{response.body().close();bodyRead.cancel(true);}
            }
            if(bytes.length>12_000_000)throw error(503,"The PDF worker output exceeded its limit.");
            if(!ResumePdfWorkerProtocol.same(ResumePdfWorkerProtocol.sign(secret,"RESPONSE","/render",time,nonce,ResumePdfWorkerProtocol.hash(bytes)),response.headers().firstValue("X-Pdf-Signature").orElse(null)))throw error(503,"The PDF worker response could not be authenticated. No document was returned.");
            if(response.statusCode()!=200){var failure=json.readTree(bytes);int status=Set.of(400,422,429,503,504).contains(response.statusCode())?response.statusCode():503;throw error(status,failure.path("message").asText("The isolated PDF worker could not finish. Your saved source is intact."));}
            var output=json.readValue(bytes,ResumePdfService.CheckedPdf.class);if(output.bytes()==null||output.bytes().length<5||output.bytes().length>8_000_000||!new String(output.bytes(),0,5,java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")||output.pages()<1||output.pages()>20||output.text()==null||output.text().isBlank()||output.text().length()>1_000_000)throw error(503,"The PDF worker returned invalid document metadata.");return output;
        }catch(ResponseStatusException known){throw known;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw error(503,"PDF export was interrupted. Your saved source is intact.");}catch(Exception unavailable){throw error(503,"The isolated PDF worker is temporarily unavailable. Retry, or download the saved LaTeX source.");}
    }
    private static ResponseStatusException error(int status,String message){return new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
