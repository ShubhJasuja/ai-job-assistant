package com.jobassistant.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.DocumentBuilderFactory;
import static org.assertj.core.api.Assertions.*;

class ResumeDocumentRendererTest {
    private final ResumeDocumentRenderer renderer=new ResumeDocumentRenderer();
    private ResumeDesign design(String template){return new ResumeDesign(template,"Asha Rao","Operations coordinator","Pune, India | asha@example.test | +91 9000000000",List.of(new ResumeDesign.Section("Summary","Coordinates supplier operations and monthly reporting."),new ResumeDesign.Section("Experience","- Prepared monthly reports for 12 suppliers.\n- Reconciled invoices worth ₹250,000 without altering the original records."),new ResumeDesign.Section("Education","Bachelor of Commerce · 2024"))).checked();}
    @Test void allTemplatesRenderTheExactSavedTextAndReadablePages()throws Exception{
        Files.createDirectories(Path.of("target/resume-design-evidence"));
        for(String template:List.of("CLASSIC","MODERN","COMPACT")){
            var design=design(template);byte[] bytes=renderer.pdf(design.text(),design);
            try(var document=Loader.loadPDF(bytes)){
                assertThat(document.getNumberOfPages()).isEqualTo(1);
                String extracted=new PDFTextStripper().getText(document);
                assertThat(extracted.replaceAll("\\s+","")).isEqualTo(design.text().replaceAll("\\s+",""));
                assertThat(document.getPage(0).getMediaBox().getWidth()).isCloseTo(595.276f,within(.1f));
            }
            Files.write(Path.of("target/resume-design-evidence/"+template.toLowerCase()+".pdf"),bytes);
        }
    }
    @Test void longContentPaginatesWithoutDroppingWordsOrOverflowing()throws Exception{
        String text="Asha Rao\nExperience\n"+"- Reconciled supplier invoices and prepared verified monthly reporting.\n".repeat(95)+"Final preserved line.";
        try(var document=Loader.loadPDF(renderer.pdf(text,design("CLASSIC")))){
            assertThat(document.getNumberOfPages()).isBetween(2,5);
            assertThat(new PDFTextStripper().getText(document).replaceAll("\\s+","")).isEqualTo(text.replaceAll("\\s+",""));
        }
    }
    @Test void compactPlainTextFitsADenseResumeWithoutDroppingContentOrShrinkingBelowReadableBounds()throws Exception{
        String text="Candidate Example\nProjects\n"+java.util.stream.IntStream.rangeClosed(1,60).mapToObj(i->"- Built Java reporting tools for team "+i+".").collect(java.util.stream.Collectors.joining("\n"));
        byte[] bytes=renderer.pdf(text,null);Files.createDirectories(Path.of("target/resume-pdf-retention"));Files.write(Path.of("target/resume-pdf-retention/compact-tailored.pdf"),bytes);
        try(var document=Loader.loadPDF(bytes)){
            assertThat(document.getNumberOfPages()).isEqualTo(1);
            assertThat(new PDFTextStripper().getText(document).replaceAll("\\s+","")).isEqualTo(text.replaceAll("\\s+",""));
            var bounds=new PDFTextStripper(){@Override protected void writeString(String value,List<org.apache.pdfbox.text.TextPosition> positions)throws IOException{for(var position:positions){assertThat(position.getFontSize()).isGreaterThanOrEqualTo(9.5f);assertThat(position.getXDirAdj()).isGreaterThanOrEqualTo(35);assertThat(position.getYDirAdj()).isLessThan(807);}super.writeString(value,positions);}};
            bounds.getText(document);
        }
    }
    @Test void trailingBlankLinesCannotCreateAnEmptySecondPage()throws Exception{
        try(var document=Loader.loadPDF(renderer.pdf("Candidate Example\nProjects\n- Built Java reporting tools.\n"+"\n".repeat(1000),null))){assertThat(document.getNumberOfPages()).isEqualTo(1);}
    }
    @Test void docxHasEditableEscapedXmlWithEverySavedCharacter()throws Exception{
        String text="Asha Rao\nProjects\n- <supplier> & invoice \"review\" ₹100";
        Map<String,byte[]> entries=new HashMap<>();
        try(var zip=new ZipInputStream(new ByteArrayInputStream(renderer.docx(text,design("MODERN"))))){ZipEntry entry;while((entry=zip.getNextEntry())!=null)entries.put(entry.getName(),zip.readAllBytes());}
        assertThat(entries).containsKeys("[Content_Types].xml","_rels/.rels","word/document.xml");
        var factory=DocumentBuilderFactory.newInstance();factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        var xml=factory.newDocumentBuilder().parse(new ByteArrayInputStream(entries.get("word/document.xml")));
        assertThat(xml.getDocumentElement().getTextContent()).isEqualTo(text.replace("\n",""));
    }
    @Test void unsupportedCharactersAndExcessivePagesFailWithoutReplacement(){
        assertThatThrownBy(()->renderer.docx("Asha\n\uFFFE",design("CLASSIC"))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid");
        assertThatThrownBy(()->renderer.docx("Asha\n\uD800",design("CLASSIC"))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("invalid");
        assertThatThrownBy(()->renderer.pdf("Asha\n\uD83D\uDE00",design("CLASSIC"))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("unsupported");
        assertThatThrownBy(()->renderer.pdf("Asha\n"+"Long line\n".repeat(1800),design("CLASSIC"))).isInstanceOf(ResponseStatusException.class).hasMessageContaining("twenty pages");
    }
    @Test void structureRoundTripsAndRefusesInvalidOrInventedDefaults(){
        var original=design("CLASSIC");assertThat(ResumeDesign.parse(original.json())).isEqualTo(original);
        assertThatThrownBy(()->new ResumeDesign("CLASSIC","","","",List.of(new ResumeDesign.Section("Experience","Original"))).checked()).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->new ResumeDesign("UNKNOWN","Asha","","",original.sections()).checked()).isInstanceOf(ResponseStatusException.class);
    }
}
