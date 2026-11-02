package com.jobassistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

@Service
public class ResumePdfService {
    public record CheckedPdf(byte[] bytes,int pages,String text) {}
    private final boolean enabled;
    private final String image;
    private final Semaphore capacity=new Semaphore(2);
    private ResumePdfWorkerClient worker;
    @org.springframework.beans.factory.annotation.Autowired(required=false) public void configureWorker(ResumePdfWorkerClient worker){this.worker=worker;}
    public ResumePdfService(@Value("${resume-pdf.enabled:false}") boolean enabled,@Value("${resume-pdf.image:pathwise-resume-tex:local}") String image){this.enabled=enabled;this.image=image;}
    public boolean enabled(){return enabled||worker!=null&&worker.configured();}
    public CheckedPdf export(String originalSource,String tailoredSource,String intended) {
        if(originalSource==null||tailoredSource==null)throw error(422,"Exact-template PDF export requires the original .tex source. A PDF-only upload cannot recover it.");
        if(!capacity.tryAcquire())throw error(429,"PDF compilation is busy. Retry shortly.");
        try {
            if(worker!=null&&worker.configured())return worker.export(originalSource,tailoredSource,intended);
            byte[] original=compile(originalSource),tailored=originalSource.equals(tailoredSource)?original:compile(tailoredSource);
            return validate(original,tailored,intended);
        } finally {capacity.release();}
    }
    byte[] compile(String source) {
        if(!enabled)throw error(503,"LaTeX PDF compiler is not configured. Download the .tex version or enable the isolated compiler.");
        if(source.length()>200000)throw error(400,"LaTeX source is too large.");
        if(!image.matches("[a-zA-Z0-9./:@_-]+"))throw error(503,"Invalid compiler image configuration.");
        String name="pathwise-tex-"+UUID.randomUUID();Process process=null;
        String engine=source.contains("\\usepackage{fontspec}")||source.contains("\\setmainfont")?"xelatex":"pdflatex";
        // No uploaded bytes are interpreted by a host shell. No host mounts, secrets, network, or shell escape.
        String script="cat > main.tex; "+engine+" -no-shell-escape -interaction=nonstopmode -halt-on-error main.tex > compile.log 2>&1 || { grep -A 2 '^!' compile.log >&2; exit 2; }; "+engine+" -no-shell-escape -interaction=nonstopmode -halt-on-error main.tex >> compile.log 2>&1 || { grep -A 2 '^!' compile.log >&2; exit 2; }; if grep -Fq -e 'Overfull \\hbox' -e 'Overfull \\vbox' compile.log; then echo 'Overfull layout: shorten the edited wording; margins and fonts were not changed.' >&2; exit 3; fi; cat main.pdf";
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            process=new ProcessBuilder("docker","run","--rm","--name",name,"--network=none","--read-only","--cap-drop=ALL","--security-opt=no-new-privileges","--memory=512m","--cpus=1","--pids-limit=128","--user=65534:65534","--tmpfs","/work:rw,nosuid,nodev,noexec,size=64m,mode=1777","--tmpfs","/tmp:rw,nosuid,nodev,noexec,size=32m,mode=1777","-i",image,"sh","-c",script).start();
            Process p=process;var output=pool.submit(()->bounded(p.getInputStream(),8_000_000));var diagnostics=pool.submit(()->bounded(p.getErrorStream(),16000));
            var input=pool.submit(()->{try(var stream=p.getOutputStream()){stream.write(source.getBytes(StandardCharsets.UTF_8));}return true;});
            if(!p.waitFor(45,TimeUnit.SECONDS)){p.destroyForcibly();throw error(504,"LaTeX compilation exceeded 45 seconds. The source was not changed.");}
            if(p.exitValue()!=0) {
                String detail=new String(diagnostics.get(2,TimeUnit.SECONDS),StandardCharsets.UTF_8).replaceAll("[\\r\\n]+"," ");
                if(detail.contains("Overfull layout"))throw error(422,"The original or tailored LaTeX overflows its layout. Shorten wording or fix the source; no fonts or margins were changed.");
                if(detail.contains("!"))throw error(422,"LaTeX compilation failed: "+detail.substring(0,Math.min(500,detail.length())));
                throw error(503,"The isolated LaTeX compiler could not start. Verify Docker and the compiler image; no PDF was exported.");
            }
            input.get(2,TimeUnit.SECONDS);byte[] pdf=output.get(2,TimeUnit.SECONDS);
            if(pdf.length<5||!new String(pdf,0,5,StandardCharsets.US_ASCII).equals("%PDF-"))throw error(422,"Compiler did not produce a PDF.");
            return pdf;
        } catch(ResponseStatusException e){throw e;}
        catch(Exception e){throw error(503,"The isolated LaTeX compiler is unavailable or its output exceeded limits.");}
        finally {
            if(process!=null&&process.isAlive())process.destroyForcibly();
            try {new ProcessBuilder("docker","rm","-f",name).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start().waitFor(5,TimeUnit.SECONDS);}catch(Exception ignored){}
        }
    }
    private static byte[] bounded(InputStream stream,int limit)throws IOException {try(stream){byte[] bytes=stream.readNBytes(limit+1);if(bytes.length>limit)throw new IOException("Output limit");return bytes;}}
    static CheckedPdf validate(byte[] original,byte[] output,String intended) {
        try(var baseline=Loader.loadPDF(original);var pdf=Loader.loadPDF(output)) {
            passive(baseline);passive(pdf);
            if(pdf.getNumberOfPages()>20||pdf.getNumberOfPages()!=baseline.getNumberOfPages())throw error(422,"Tailoring changed the page count. Shorten wording before exporting; template dimensions were not altered.");
            for(int i=0;i<pdf.getNumberOfPages();i++) {
                var a=baseline.getPage(i).getMediaBox();var b=pdf.getPage(i).getMediaBox();
                if(a.getWidth()!=b.getWidth()||a.getHeight()!=b.getHeight())throw error(422,"PDF page dimensions differ from the original.");
            }
            var stripper=new PDFTextStripper() {
                @Override protected void processTextPosition(org.apache.pdfbox.text.TextPosition p) {
                    var box=getCurrentPage().getCropBox();
                    if(p.getXDirAdj() < -2 || p.getYDirAdj() < -2 || p.getXDirAdj()+p.getWidthDirAdj()>box.getWidth()+2 || p.getYDirAdj()>box.getHeight()+2)
                        throw error(422,"PDF text extends outside the page. Fix the source layout before exporting.");
                    super.processTextPosition(p);
                }
            };stripper.setSortByPosition(false);
            String text=stripper.getText(pdf),baseText=stripper.getText(baseline),normalized=normalize(text);
            if(text.isBlank()||text.contains("\uFFFD"))throw error(422,"PDF text is missing or contains replacement characters. Check the template's fonts and Unicode mappings.");
            Set<String> baselineWords=ResumeRevision.concepts(baseText),required=ResumeRevision.concepts(intended),actual=ResumeRevision.concepts(text);
            required.retainAll(baselineWords);
            if(!actual.containsAll(required))throw error(422,"PDF text extraction is missing original content. Fix the template's reading order or font mappings before export.");
            int position=0;
            for(String line:intended.split("\\R"))if(ResumeRevision.editable(line)) {
                String wanted=normalize(line.replaceFirst("^\\s*(?:[-*•▪●]|\\d+[.)])\\s*",""));
                int found=normalized.indexOf(wanted,position);
                if(found<0)throw error(422,"PDF extraction does not contain the intended resume bullets in order. No download was returned; check font mappings, wrapping and column reading order.");
                position=found+wanted.length();
            }
            return new CheckedPdf(output,pdf.getNumberOfPages(),text);
        } catch(ResponseStatusException e){throw e;}catch(IOException e){throw error(422,"Generated PDF could not be read and validated.");}
    }
    private static String normalize(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    private static void passive(org.apache.pdfbox.pdmodel.PDDocument document){var catalog=document.getDocumentCatalog().getCOSObject();if(catalog.getDictionaryObject(org.apache.pdfbox.cos.COSName.getPDFName("OpenAction")) instanceof org.apache.pdfbox.cos.COSDictionary action&&!"GoTo".equals(action.getNameAsString(org.apache.pdfbox.cos.COSName.S)))throw error(422,"PDF exports cannot contain active scripts or automatic document actions.");checkObject(catalog,Collections.newSetFromMap(new IdentityHashMap<>()),0);}
    private static void checkObject(org.apache.pdfbox.cos.COSBase value,Set<org.apache.pdfbox.cos.COSBase> seen,int depth){
        if(value==null||!seen.add(value))return;if(depth>100||seen.size()>20000)throw error(422,"The PDF object structure exceeds the document validation limit.");
        if(value instanceof org.apache.pdfbox.cos.COSObject object){checkObject(object.getObject(),seen,depth+1);return;}
        if(value instanceof org.apache.pdfbox.cos.COSDictionary dictionary){
            String action=dictionary.getNameAsString(org.apache.pdfbox.cos.COSName.S);
            if(java.util.stream.Stream.of("JS","AA","EF","EmbeddedFiles","XFA","RichMediaContent").anyMatch(key->dictionary.containsKey(org.apache.pdfbox.cos.COSName.getPDFName(key)))||Set.of("JavaScript","Launch","SubmitForm","ImportData","GoToR","GoToE","Rendition","Movie","Sound").contains(Objects.toString(action,"")))throw error(422,"PDF exports cannot contain active scripts, automatic actions, external file actions or embedded attachments.");
            if("URI".equals(action)){String link=dictionary.getString(org.apache.pdfbox.cos.COSName.URI);try{if(!Set.of("http","https","mailto","tel").contains(Objects.toString(java.net.URI.create(link).getScheme(),"").toLowerCase(Locale.ROOT)))throw new IllegalArgumentException();}catch(Exception invalid){throw error(422,"PDF links must use supported web, email or phone destinations.");}}
            for(var child:dictionary.getValues())checkObject(child,seen,depth+1);
        }else if(value instanceof org.apache.pdfbox.cos.COSArray array)for(var child:array)checkObject(child,seen,depth+1);
    }
    private static ResponseStatusException error(int code,String message){return new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
