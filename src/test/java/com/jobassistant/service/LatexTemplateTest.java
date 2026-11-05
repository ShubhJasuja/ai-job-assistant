package com.jobassistant.service;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;

class LatexTemplateTest {
    static String fixture() throws Exception {
        try(var stream=LatexTemplateTest.class.getResourceAsStream("/resume-template.tex")) {
            return new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    @Test void preservesTemplateMacrosFormattingLinksAndSpecialCharacters() throws Exception {
        String source=fixture(),original=LatexTemplate.extract(source);
        String proposed=original.replace("Created Java services and utilized", "Developed Java services and used");
        String tailored=LatexTemplate.apply(source,original,proposed);
        assertEquals(source.replace("{Created} Java services and utilized","{Developed} Java services and used"),tailored);
        assertEquals(proposed,LatexTemplate.extract(tailored));
        assertEquals(source,LatexTemplate.apply(source,original,original));
        assertTrue(original.contains("99% availability for R&D"));
        assertTrue(original.contains("$500 budgets and issue #42"));
    }
    @Test void rejectsHeadingChangesAndMalformedSource() throws Exception {
        String source=fixture(),original=LatexTemplate.extract(source);
        assertThrows(Exception.class,()->LatexTemplate.apply(source,original,original.replace("Alex Example","Someone Else")));
        assertThrows(Exception.class,()->LatexTemplate.extract("\\begin{document}\\resumeItem{broken\\end{document}"));
    }
    @Test void ignoresCommandsInCommentsAndPreservesCommentsAndEscapesWhenEditing() {
        String source = """
            \\documentclass{article}
            % \\begin{document}
            \\begin{document}
            \\begin{itemize}
            % \\item Developed Python services.
            \\item Used Java with 99\\% availability. % \\item Hidden SQL line
            \\item Prepared reports. \\\\% \\resumeItem{Hidden Go line}
            \\end{itemize}
            \\end{document}
            % \\end{document}
            """;
        String original = LatexTemplate.extract(source);
        assertEquals("- Used Java with 99% availability.\n- Prepared reports.", original);
        String revised = original.replace("Used Java", "Utilized Java");
        assertEquals(source.replace("Used Java", "Utilized Java"), LatexTemplate.apply(source,original,revised));
        assertThrows(Exception.class, () -> LatexTemplate.apply(source,original,original + "\n- Developed Python services."));
    }
}
