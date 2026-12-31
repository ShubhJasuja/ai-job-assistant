package com.jobassistant.service;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import java.io.ByteArrayOutputStream;
import static org.junit.jupiter.api.Assertions.*;
class ResumeTextExtractorTest {
    ResumeTextExtractor extractor = new ResumeTextExtractor();
    @Test void extractsTextPdf() throws Exception {
        try(var document = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            var page = new PDPage(); document.addPage(page);
            try(var stream = new PDPageContentStream(document,page)) {
                stream.beginText(); stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA),12);
                stream.newLineAtOffset(40,700); stream.showText("Java engineer with verified experience"); stream.endText();
            }
            document.save(bytes);
            assertTrue(extractor.extract(new MockMultipartFile("file","resume.pdf","application/pdf",bytes.toByteArray())).contains("Java engineer"));
        }
    }
    @Test void rejectsMalformedAndOversizedFiles() {
        assertThrows(ResponseStatusException.class,()->extractor.extract(new MockMultipartFile("file","resume.pdf","application/pdf","invalid".getBytes())));
        assertThrows(ResponseStatusException.class,()->extractor.extract(new MockMultipartFile("file","resume.pdf","application/pdf",new byte[1000001])));
    }
    @Test void rejectsCompressedPdfWhenExtractedTextExceedsTheLimit() throws Exception {
        try(var document=new PDDocument();var bytes=new ByteArrayOutputStream()){
            var font=new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for(int index=0;index<19;index++){
                var page=new PDPage();document.addPage(page);
                try(var stream=new PDPageContentStream(document,page)){
                    stream.beginText();stream.setFont(font,7);stream.setLeading(12);stream.newLineAtOffset(35,720);
                    for(int line=0;line<55;line++){
                        stream.showText("Candidate built and maintained Java services for inventory, authentication, validation, and billing.");
                        stream.newLine();
                    }
                    stream.endText();
                }
            }
            document.save(bytes);
            assertTrue(bytes.size()<1_000_000);
            var file=new MockMultipartFile("file","resume.pdf","application/pdf",bytes.toByteArray());
            var error=assertThrows(ResponseStatusException.class,()->extractor.extract(file));
            assertEquals(400,error.getStatusCode().value());
            assertTrue(error.getReason().contains("100,000"));
        }
    }
}
