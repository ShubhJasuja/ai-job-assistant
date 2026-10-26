package com.jobassistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.io.IOException;
import java.util.Locale;

/** Extracts text only; uploaded bytes are never persisted or executed. */
public class ResumeTextExtractor {
    public String extract(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 1_000_000) throw invalid("Choose a PDF up to 1 MB.");
        if (file.getOriginalFilename() == null || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".pdf")) throw invalid("Choose a PDF file.");
        try (var document = Loader.loadPDF(file.getBytes())) {
            if (document.isEncrypted() || !document.getCurrentAccessPermission().canExtractContent()) throw invalid("Use an unencrypted PDF that permits text extraction.");
            if (document.getNumberOfPages() > 20) throw invalid("Resume PDFs must have at most 20 pages.");
            String text = new PDFTextStripper().getText(document).trim();
            if (text.isBlank()) throw invalid("No text found. For scanned PDFs, paste the resume text instead.");
            if (text.length() > 100000) throw invalid("Resume text exceeds 100,000 characters.");
            return text;
        } catch (IOException e) { throw invalid("Could not read this PDF. Use an unencrypted text PDF or paste your resume."); }
    }
    private ResponseStatusException invalid(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
}
