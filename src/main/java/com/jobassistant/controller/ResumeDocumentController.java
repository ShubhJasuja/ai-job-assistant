package com.jobassistant.controller;

import com.jobassistant.service.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.Objects;

@RestController @RequestMapping("/api/v1/resumes")
public class ResumeDocumentController {
    private final ResumeService resumes;private final ResumeDocumentRenderer renderer;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.context.ApplicationEventPublisher events;
    @org.springframework.beans.factory.annotation.Autowired private CurrentUserService current;
    @org.springframework.beans.factory.annotation.Autowired private OriginalResumePdf originals;
    public ResumeDocumentController(ResumeService resumes,ResumeDocumentRenderer renderer){this.resumes=resumes;this.renderer=renderer;}
    @GetMapping("/{id}/document/{type}")
    public ResponseEntity<byte[]> export(@PathVariable Long id,@PathVariable String type,@RequestParam Long revision){
        if(!type.equals("pdf")&&!type.equals("docx"))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Document format not found.");
        var saved=resumes.getById(id);
        if(!Objects.equals(saved.getRevision(),revision))throw new ResponseStatusException(HttpStatus.CONFLICT,"This resume changed. Reopen it before exporting.");
        if("LATEX".equals(saved.getFormat()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Use the original LaTeX export to retain this template.");
        byte[] bytes=type.equals("pdf")&&saved.getDesign()==null?originals.read(id,saved.getContent()):null;
        if(bytes==null)bytes=type.equals("pdf")?renderer.pdf(saved.getContent(),saved.getDesign()):renderer.docx(saved.getContent(),saved.getDesign());
        if(!Objects.equals(resumes.getById(id).getRevision(),revision))throw new ResponseStatusException(HttpStatus.CONFLICT,"The resume changed while exporting. Retry from the latest saved version.");
        events.publishEvent(new ProductInsightService.ExportEvent(current.getCurrentUserId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(type.equals("pdf")?"application/pdf":"application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
            .header("Content-Disposition","attachment; filename=\"resume-"+id+"."+type+"\"").header("X-Resume-Revision",revision.toString()).body(bytes);
    }
}
