package com.jobassistant.service;

import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.awt.Color;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.zip.*;

/** Deterministic, network-free typesetting of the exact saved text. No browser or shell is involved. */
@Service
public class ResumeDocumentRenderer {
    private final Semaphore capacity=new Semaphore(2);
    private static final Set<String> COMMON=Set.of("summary","profile","experience","work experience","education","projects","skills","technical skills","certifications","achievements","languages","volunteering");
    private record Line(String text,boolean heading,boolean name){}
    private List<Line> lines(String text,ResumeDesign design){
        if(text==null||text.isBlank()||text.length()>100000)throw error(422,"Save a non-empty resume of at most 100,000 characters before exporting.");
        Set<String> headings=new HashSet<>(COMMON);
        if(design!=null)design.sections().forEach(s->headings.add(s.heading().toLowerCase(Locale.ROOT)));
        List<Line> result=new ArrayList<>();boolean first=true;
        for(String line:text.replace("\r\n","\n").replace('\r','\n').split("\n",-1)){
            line=line.replace('\t',' ');
            if(line.codePoints().anyMatch(c->Character.isISOControl(c)||(c>=0xD800&&c<=0xDFFF)||c==0xFFFE||c==0xFFFF))throw error(422,"Remove invalid or control characters before exporting this resume.");
            result.add(new Line(line,headings.contains(line.strip().toLowerCase(Locale.ROOT)),first&&!line.isBlank()));
            if(!line.isBlank())first=false;
        }
        return result;
    }
    public byte[] pdf(String text,ResumeDesign design){
        if(!capacity.tryAcquire())throw error(429,"Resume export is busy. Retry shortly.");
        try(PDDocument document=new PDDocument();var regular=resource("NotoSans-Regular.ttf");var bold=resource("NotoSans-Bold.ttf")){
            PDFont body=PDType0Font.load(document,regular),strong=PDType0Font.load(document,bold);
            boolean compact=design!=null&&"COMPACT".equals(design.template()),modern=design!=null&&"MODERN".equals(design.template());
            var settings=new Layout(compact?40:48,compact?9.5f:10.5f,compact?20:23,1.45f,compact?4:6,compact?7:9);
            var content=lines(text,design);var plan=plan(content,body,strong,settings);
            // Only plain-text exports use bounded fitting. Explicit designs and LaTeX retain their chosen layout.
            if(design==null&&plan.pages()==2){
                for(var candidate:List.of(new Layout(40,10,22,1.3f,4,7),new Layout(36,9.5f,20,1.25f,4,6))){
                    var fitted=plan(content,body,strong,candidate);if(fitted.pages()==1){plan=fitted;settings=candidate;break;}
                }
            }
            PDPageContentStream stream=null;int page=-1;
            try{
                for(var row:plan.rows()){
                    if(row.page()!=page){if(stream!=null)stream.close();var next=new PDPage(PDRectangle.A4);document.addPage(next);stream=new PDPageContentStream(document,next);page=row.page();}
                    if(!row.text().isEmpty()){
                        stream.setNonStrokingColor(modern&&(row.heading()||row.name())?new Color(49,82,160):new Color(23,28,41));
                        stream.beginText();stream.setFont(row.font(),row.size());stream.newLineAtOffset(settings.margin(),row.y());stream.showText(row.text());stream.endText();
                    }
                    if(row.rule()&&!compact){stream.setStrokingColor(new Color(217,223,232));stream.setLineWidth(.5f);stream.moveTo(settings.margin(),row.y()-4);stream.lineTo(PDRectangle.A4.getWidth()-settings.margin(),row.y()-4);stream.stroke();}
                }
            }finally{if(stream!=null)stream.close();}
            document.getDocumentInformation().setTitle("Resume");
            ByteArrayOutputStream output=new ByteArrayOutputStream();document.save(output);
            // Font subset/ToUnicode mappings are finalized on save; validate the bytes the user receives.
            try(var saved=org.apache.pdfbox.Loader.loadPDF(output.toByteArray())){
                String extracted=new PDFTextStripper().getText(saved);
                if(!compactText(extracted).equals(compactText(text)))throw error(422,"PDF text validation failed. No export was returned; check unsupported characters.");
            }
            return output.toByteArray();
        }catch(ResponseStatusException e){throw e;}catch(IllegalArgumentException e){throw error(422,"The document contains a character unsupported by the export font. Your saved text is unchanged; use DOCX or the original LaTeX template.");}
        catch(IOException e){throw error(503,"Resume export is temporarily unavailable.");}
        finally{capacity.release();}
    }
    private record Layout(float margin,float body,float name,float lineHeight,float blank,float headingGap){}
    private record Row(String text,PDFont font,float size,float y,int page,boolean heading,boolean name,boolean rule){}
    private record Plan(List<Row> rows,int pages){}
    private Plan plan(List<Line> lines,PDFont body,PDFont strong,Layout layout)throws IOException{
        List<Row> rows=new ArrayList<>();int page=0;float y=PDRectangle.A4.getHeight()-layout.margin();
        for(var line:lines){
            boolean blank=line.text().isBlank();float size=line.name()?layout.name():line.heading()?11:layout.body();
            float leading=blank?layout.blank():size*layout.lineHeight(),space=line.heading()?layout.headingGap():0;
            PDFont font=line.name()||line.heading()?strong:body;var wrapped=wrap(line.text(),font,size,PDRectangle.A4.getWidth()-2*layout.margin());
            for(int i=0;i<wrapped.size();i++){
                float gap=i==0?space:0,reserve=line.heading()?leading+layout.body()*layout.lineHeight():leading;
                if(y-gap-reserve<layout.margin()){
                    if(blank)continue; // Trailing whitespace must never create an empty extra page.
                    if(++page>=20)throw error(422,"This resume exceeds twenty pages. Shorten the content before exporting.");
                    y=PDRectangle.A4.getHeight()-layout.margin();
                }
                y-=gap+leading;
                rows.add(new Row(wrapped.get(i),font,size,y,page,line.heading(),line.name(),line.heading()&&i==wrapped.size()-1));
            }
        }
        return new Plan(rows,page+1);
    }
    private static String compactText(String text){return text.replaceAll("[\\s\\p{Z}]+","");}
    private InputStream resource(String name)throws IOException{var stream=getClass().getResourceAsStream("/fonts/"+name);if(stream==null)throw new IOException("Export font unavailable");return stream;}
    private List<String> wrap(String line,PDFont font,float size,float max)throws IOException{
        if(line.isEmpty())return List.of("");
        List<String> result=new ArrayList<>();StringBuilder current=new StringBuilder();float width=0;
        for(int point:line.codePoints().toArray()){
            String character=new String(Character.toChars(point));float advance=font.getStringWidth(character)*size/1000;
            if(width+advance>max&&current.length()>0){
                int space=current.lastIndexOf(" ");
                if(space>0){result.add(current.substring(0,space));String rest=current.substring(space+1);current.setLength(0);current.append(rest);width=font.getStringWidth(rest)*size/1000;}
                else{result.add(current.toString());current.setLength(0);width=0;}
            }
            current.append(character);width+=advance;
        }
        if(!current.isEmpty())result.add(current.toString());return result;
    }
    public byte[] docx(String text,ResumeDesign design){
        StringBuilder paragraphs=new StringBuilder();
        boolean modern=design!=null&&"MODERN".equals(design.template()),compact=design!=null&&"COMPACT".equals(design.template());
        for(Line line:lines(text,design)){
            int size=line.name()?44:line.heading()?23:compact?19:21;
            paragraphs.append("<w:p><w:pPr><w:spacing w:after=\"").append(line.heading()?100:compact?40:70).append("\"/>");
            if(line.heading())paragraphs.append("<w:keepNext/>");
            paragraphs.append("</w:pPr><w:r><w:rPr><w:rFonts w:ascii=\"Noto Sans\" w:hAnsi=\"Noto Sans\"/><w:sz w:val=\"").append(size).append("\"/>");
            if(line.heading()||line.name())paragraphs.append("<w:b/>");
            if(modern&&(line.heading()||line.name()))paragraphs.append("<w:color w:val=\"3152A0\"/>");
            paragraphs.append("</w:rPr><w:t xml:space=\"preserve\">").append(xml(line.text())).append("</w:t></w:r></w:p>");
        }
        try(var output=new ByteArrayOutputStream();var zip=new ZipOutputStream(output,StandardCharsets.UTF_8)){
            entry(zip,"[Content_Types].xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>");
            entry(zip,"_rels/.rels","<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>");
            entry(zip,"word/document.xml","<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"+paragraphs+"<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"960\" w:right=\"960\" w:bottom=\"960\" w:left=\"960\"/></w:sectPr></w:body></w:document>");
            zip.finish();return output.toByteArray();
        }catch(IOException e){throw error(503,"Document export is temporarily unavailable.");}
    }
    private static void entry(ZipOutputStream zip,String path,String text)throws IOException{zip.putNextEntry(new ZipEntry(path));zip.write(text.getBytes(StandardCharsets.UTF_8));zip.closeEntry();}
    private static String xml(String text){return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&apos;");}
    private static ResponseStatusException error(int code,String message){return new ResponseStatusException(HttpStatus.valueOf(code),message);}
}
