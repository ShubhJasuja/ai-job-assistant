package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import javax.imageio.ImageIO;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named="resume.pdf.integration",matches="true")
class ResumeLatexIntegrationTest {
    @Test void realCompilerPreservesLayoutAndExtractableTailoredText() throws Exception {
        String source=LatexTemplateTest.fixture(),original=LatexTemplate.extract(source);
        String proposed=ResumeRevision.apply(original,ResumeRevision.local(original,"Required Java services PostgreSQL"),false).text();
        assertNotEquals(original,proposed);
        String tailored=LatexTemplate.apply(source,original,proposed);
        var compiler=new ResumePdfService(true,"pathwise-resume-tex:local");
        var before=compiler.export(source,source,original);
        var after=compiler.export(source,tailored,proposed);
        assertEquals(1,after.pages());assertTrue(after.text().contains("Developed"));assertFalse(after.text().contains("Created"));
        Path directory=Path.of("target/resume-pdf-tests");Files.createDirectories(directory);
        Files.write(directory.resolve("original.pdf"),before.bytes());Files.write(directory.resolve("tailored.pdf"),after.bytes());
        for(String name:new String[]{"original","tailored"})try(var pdf=Loader.loadPDF(directory.resolve(name+".pdf").toFile())) {
            assertTrue(pdf.getPage(0).getAnnotations().size()>=2);
            ImageIO.write(new PDFRenderer(pdf).renderImageWithDPI(0,110),"png",directory.resolve(name+".png").toFile());
        }
        assertThrows(Exception.class,()->ResumePdfService.validate(before.bytes(),after.bytes(),proposed.replace("Developed","Invented")));
    }
    @Test void malformedAndOverflowingSourcesFailWithoutPdf() {
        var compiler=new ResumePdfService(true,"pathwise-resume-tex:local");
        assertThrows(Exception.class,()->compiler.compile("\\documentclass{article}\\begin{document}\\unknowncommand\\end{document}"));
        assertThrows(Exception.class,()->compiler.compile("\\documentclass{article}\\begin{document}\\hbox to 1pt{Overflowing content}\\end{document}"));
    }
}
