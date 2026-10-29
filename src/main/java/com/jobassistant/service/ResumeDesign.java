package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;

/** User-confirmed structure only: importing text never invents personal details or achievements. */
public record ResumeDesign(String template, String fullName, String headline, String contact, List<Section> sections) {
    public record Section(String heading, String body) {}
    private static final ObjectMapper JSON=new ObjectMapper();
    public ResumeDesign checked() {
        if(!Set.of("CLASSIC","MODERN","COMPACT").contains(template==null?"":template))throw invalid("Choose a supported resume template.");
        String name=field(fullName,160),role=field(headline,250),details=field(contact,1000);
        if(name.isBlank())throw invalid("Add your name before saving the resume.");
        if(sections==null||sections.isEmpty()||sections.size()>20)throw invalid("Add between one and twenty resume sections.");
        List<Section> clean=new ArrayList<>();
        for(Section section:sections){
            if(section==null)throw invalid("A resume section is missing.");
            String heading=field(section.heading(),120),body=field(section.body(),20000);
            if(heading.isBlank())throw invalid("Give each section a heading.");
            clean.add(new Section(heading,body));
        }
        ResumeDesign result=new ResumeDesign(template,name,role,details,List.copyOf(clean));
        if(clean.stream().allMatch(section->section.body().isBlank()))throw invalid("Add content to at least one resume section.");
        if(result.text().length()>100000)throw invalid("Resume content exceeds 100,000 characters.");
        return result;
    }
    public String text(){
        List<String> blocks=new ArrayList<>();blocks.add(fullName);
        if(headline!=null&&!headline.isBlank())blocks.add(headline);
        if(contact!=null&&!contact.isBlank())blocks.add(contact);
        for(Section section:sections)if(!section.body().isBlank()){blocks.add("");blocks.add(section.heading());blocks.add(section.body());}
        return String.join("\n",blocks);
    }
    public String json(){try{return JSON.writeValueAsString(this);}catch(Exception e){throw new IllegalStateException("Cannot save resume structure",e);}}
    public static ResumeDesign parse(String source){if(source==null)return null;try{return JSON.readValue(source,ResumeDesign.class).checked();}catch(ResponseStatusException e){throw e;}catch(Exception e){throw new IllegalStateException("Saved resume structure could not be read",e);}}
    private static String field(String value,int limit){
        value=value==null?"":value.replace("\r\n","\n").replace('\r','\n').strip();
        if(value.length()>limit||value.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n'&&c!='\t'||c>=0xD800&&c<=0xDFFF||c==0xFFFE||c==0xFFFF))throw invalid("A resume field is too long or contains unsupported control characters.");
        return value;
    }
    private static ResponseStatusException invalid(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
