package com.jobassistant.controller;

import com.jobassistant.repository.WorkspaceItemRepository;
import com.jobassistant.service.*;
import com.jobassistant.entity.WorkspaceItem;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.util.*;

@RestController @RequestMapping("/api/v1/resume-studio/versions")
public class ResumeExportController {
    private final WorkspaceItemRepository items;private final CurrentUserService current;private final ResumePdfService pdf;private final TransactionTemplate transactions;
    @org.springframework.beans.factory.annotation.Autowired private ResumeDocumentRenderer renderer;
    @org.springframework.beans.factory.annotation.Autowired private OriginalResumePdf originals;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.context.ApplicationEventPublisher events;
    public ResumeExportController(WorkspaceItemRepository items,CurrentUserService current,ResumePdfService pdf,org.springframework.transaction.PlatformTransactionManager manager){this.items=items;this.current=current;this.pdf=pdf;this.transactions=new TransactionTemplate(manager);}
    record Snapshot(String originalSource,String source,String content,String original,Long revision,String design,Long resumeId) {}
    private Snapshot read(Long id,Long revision) {
        return transactions.execute(status->{var item=items.findByIdAndUserId(id,current.getCurrentUserId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Resume version not found"));
            try{entityManager.refresh(item);}catch(jakarta.persistence.EntityNotFoundException deleted){throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Resume version not found");}
            if(item.getKind()!=WorkspaceItem.Kind.RESUME_VERSION)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Resume version not found");
            if(!Objects.equals(revision,item.getRevision()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Version changed. Reopen it before export.");
            if(!item.isReviewed())throw new ResponseStatusException(HttpStatus.CONFLICT,"Review and approve this saved version before export.");
            return new Snapshot(item.getOriginalLatexSource(),item.getLatexSource(),item.getContent(),item.getOriginalContent(),item.getRevision(),item.getOriginalDesignSource(),item.getResume()==null?null:item.getResume().getId());});
    }
    @GetMapping("/{id}/pdf") public ResponseEntity<byte[]> export(@PathVariable Long id,@RequestParam Long revision,@RequestParam(defaultValue="false") boolean original) {
        var saved=read(id,revision);
        if(saved.source()==null){
            String content=original?saved.original():saved.content();
            byte[] bytes=saved.resumeId()!=null&&saved.design()==null?originals.read(saved.resumeId(),content):null;
            if(bytes==null)bytes=renderer.pdf(content,ResumeDesign.parse(saved.design()));read(id,revision);events.publishEvent(new ProductInsightService.ExportEvent(current.getCurrentUserId()));
            return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).cacheControl(CacheControl.noStore()).header("Content-Disposition","attachment; filename=\"tailored-resume-"+id+".pdf\"").header("X-Resume-Revision",revision.toString()).body(bytes);
        }
        var output=pdf.export(saved.originalSource(),original?saved.originalSource():saved.source(),original?saved.original():saved.content());
        read(id,revision); // Refuse a stale export if another tab changed or unapproved the version during compilation.
        events.publishEvent(new ProductInsightService.ExportEvent(current.getCurrentUserId()));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).header("Content-Disposition","attachment; filename=\""+(original?"original":"tailored")+"-resume-"+id+".pdf\"").header("Cache-Control","no-store").header("X-Resume-Revision",revision.toString()).header("X-PDF-Validation","extractable-text-and-page-layout-checked").header("X-PDF-Pages",String.valueOf(output.pages())).body(output.bytes());
    }
    @GetMapping("/{id}/docx") public ResponseEntity<byte[]> docx(@PathVariable Long id,@RequestParam Long revision){
        var saved=read(id,revision);byte[] bytes=renderer.docx(saved.content(),ResumeDesign.parse(saved.design()));read(id,revision);events.publishEvent(new ProductInsightService.ExportEvent(current.getCurrentUserId()));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")).header("Content-Disposition","attachment; filename=\"tailored-resume-"+id+".docx\"").header("X-Resume-Revision",revision.toString()).body(bytes);
    }
    @GetMapping("/{id}/tex") public ResponseEntity<byte[]> source(@PathVariable Long id,@RequestParam Long revision) {
        var saved=read(id,revision);if(saved.source()==null)throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"No original LaTeX source exists for this version.");
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).header("Cache-Control","no-store").header("Content-Disposition","attachment; filename=\"tailored-resume-"+id+".tex\"").body(saved.source().getBytes(StandardCharsets.UTF_8));
    }
}
