package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ResumePdfWorkerTest {
    @Test void exportedPdfsRejectActiveDocumentActions()throws Exception{
        try(var document=new org.apache.pdfbox.pdmodel.PDDocument();var bytes=new java.io.ByteArrayOutputStream()){
            var page=new org.apache.pdfbox.pdmodel.PDPage();document.addPage(page);try(var content=new org.apache.pdfbox.pdmodel.PDPageContentStream(document,page)){content.beginText();content.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA),12);content.newLineAtOffset(50,750);content.showText("Owned resume text");content.endText();}
            document.getDocumentCatalog().setOpenAction(new org.apache.pdfbox.pdmodel.interactive.action.PDActionJavaScript("app.alert('owned fixture')"));document.save(bytes);
            assertThatThrownBy(()->ResumePdfService.validate(bytes.toByteArray(),bytes.toByteArray(),"Owned resume text")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("active scripts");
            var automatic=new org.apache.pdfbox.pdmodel.interactive.action.PDActionURI();automatic.setURI("https://example.test/automatic");document.getDocumentCatalog().setOpenAction(automatic);bytes.reset();document.save(bytes);assertThatThrownBy(()->ResumePdfService.validate(bytes.toByteArray(),bytes.toByteArray(),"Owned resume text")).hasMessageContaining("automatic document actions");
        }
    }
    private static String secret(){byte[] bytes=new byte[64];new java.security.SecureRandom().nextBytes(bytes);return Base64.getEncoder().encodeToString(bytes);}
    private static HttpRequest request(URI origin,String secret,String nonce,byte[] body){String time=Long.toString(Instant.now().getEpochSecond()),hash=ResumePdfWorkerProtocol.hash(body);return HttpRequest.newBuilder(origin.resolve("/render")).header("X-Pdf-Time",time).header("X-Pdf-Nonce",nonce).header("X-Pdf-Hash",hash).header("X-Pdf-Signature",ResumePdfWorkerProtocol.sign(secret,"POST","/render",time,nonce,hash)).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();}
    @Test void authenticationBindsMethodPathAndBytesAndRejectsWeakConfiguration(){
        String key=secret(),hash=ResumePdfWorkerProtocol.hash("owned".getBytes(StandardCharsets.UTF_8));var signature=ResumePdfWorkerProtocol.sign(key,"POST","/render","1","nonce",hash);
        assertThat(ResumePdfWorkerProtocol.same(signature,ResumePdfWorkerProtocol.sign(key,"POST","/render","1","nonce",hash))).isTrue();assertThat(ResumePdfWorkerProtocol.same(signature,ResumePdfWorkerProtocol.sign(key,"GET","/render","1","nonce",hash))).isFalse();assertThat(ResumePdfWorkerProtocol.same(signature,ResumePdfWorkerProtocol.sign(key,"POST","/other","1","nonce",hash))).isFalse();
        assertThatThrownBy(()->ResumePdfWorkerProtocol.key("x".repeat(64))).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->ResumePdfWorkerClient.origin("http://untrusted.example.test")).isInstanceOf(IllegalArgumentException.class);assertThatThrownBy(()->ResumePdfWorkerClient.origin("https://user:password@example.test/path")).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void invalidRequestsAreAuthenticatedBeforeParsingAndNonceReplayIsRejected()throws Exception{
        String key=secret();var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);server.createContext("/",new ResumePdfWorker(key)::handle);server.start();
        try{URI origin=URI.create("http://127.0.0.1:"+server.getAddress().getPort());var client=HttpClient.newHttpClient();byte[] body="{}".getBytes(StandardCharsets.UTF_8);
            assertThat(client.send(request(origin,secret(),UUID.randomUUID().toString(),body),HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
            var approved=request(origin,key,UUID.randomUUID().toString(),body);var invalid=client.send(approved,HttpResponse.BodyHandlers.ofString());assertThat(invalid.statusCode()).isEqualTo(422);assertThat(invalid.headers().firstValue("X-Pdf-Signature")).isPresent();
            assertThat(client.send(approved,HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
        }finally{server.stop(0);}
    }
    @Test void clientAcceptsOnlyAnAuthenticatedWorkerReplyAndDoesNotLeakSourceOnFailure()throws Exception{
        String key=secret();var json=new ObjectMapper();var valid=new java.util.concurrent.atomic.AtomicBoolean(true);var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),4);
        server.createContext("/render",exchange->{byte[] request=exchange.getRequestBody().readAllBytes();assertThat(ResumePdfWorkerProtocol.hash(request)).isEqualTo(exchange.getRequestHeaders().getFirst("X-Pdf-Hash"));byte[] output=json.writeValueAsBytes(new ResumePdfService.CheckedPdf("%PDF-owned-fixture".getBytes(StandardCharsets.US_ASCII),1,"Owned resume text"));if(valid.get())exchange.getResponseHeaders().set("X-Pdf-Signature",ResumePdfWorkerProtocol.sign(key,"RESPONSE","/render",exchange.getRequestHeaders().getFirst("X-Pdf-Time"),exchange.getRequestHeaders().getFirst("X-Pdf-Nonce"),ResumePdfWorkerProtocol.hash(output)));exchange.sendResponseHeaders(200,output.length);exchange.getResponseBody().write(output);exchange.close();});server.start();
        try{var client=new ResumePdfWorkerClient("http://127.0.0.1:"+server.getAddress().getPort(),key,json);assertThat(client.export("saved original","saved tailored","Owned resume text").pages()).isEqualTo(1);valid.set(false);assertThatThrownBy(()->client.export("private source must not appear","tailored","intended")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("could not be authenticated").hasMessageNotContaining("private source");}finally{server.stop(0);}
    }
}
