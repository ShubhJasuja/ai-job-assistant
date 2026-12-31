package com.jobassistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.io.IOException;
import java.io.StringWriter;
import java.util.Locale;
import java.util.concurrent.Semaphore;

/** Bounded text-PDF validation. Retention is an explicit authenticated import, never execution. */
public class ResumeTextExtractor {
    private static final int TEXT_LIMIT=100_000;
    private static final Semaphore PARSERS=new Semaphore(2);
    public record Source(String content,byte[] bytes,int pages){}
    public String extract(MultipartFile file) {return read(file).content();}
    public Source read(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 1_000_000) throw invalid("Choose a PDF up to 1 MB.");
        if (file.getOriginalFilename() == null || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".pdf")) throw invalid("Choose a PDF file.");
        if(!PARSERS.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"PDF import is busy. Try again shortly.");
        try{return parse(file);}finally{PARSERS.release();}
    }
    private Source parse(MultipartFile file){
        byte[] bytes;
        try {bytes=file.getBytes();}catch(IOException e){throw invalid("Could not read this PDF.");}
        try (var document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted() || !document.getCurrentAccessPermission().canExtractContent()) throw invalid("Use an unencrypted PDF that permits text extraction.");
            if (document.getNumberOfPages() > 20) throw invalid("Resume PDFs must have at most 20 pages.");
            try {ResumePdfService.passive(document);}catch(ResponseStatusException unsafe){throw invalid("Use a static resume PDF without scripts, embedded files or interactive actions.");}
            var output=new StringWriter(){
                private void reserve(int length){
                    if(length>TEXT_LIMIT-getBuffer().length())throw invalid("Resume text exceeds 100,000 characters.");
                }
                @Override public void write(int ch){reserve(1);super.write(ch);}
                @Override public void write(char[] chars,int offset,int length){reserve(length);super.write(chars,offset,length);}
                @Override public void write(String value,int offset,int length){reserve(length);super.write(value,offset,length);}
                @Override public void write(String value){reserve(value.length());super.write(value);}
            };
            new PDFTextStripper().writeText(document,output);
            String text = output.toString().trim();
            if (text.isBlank()) throw invalid("No text found. For scanned PDFs, paste the resume text instead.");
            return new Source(text,bytes,document.getNumberOfPages());
        } catch (IOException e) { throw invalid("Could not read this PDF. Use an unencrypted text PDF or paste your resume."); }
    }
    private ResponseStatusException invalid(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
}
