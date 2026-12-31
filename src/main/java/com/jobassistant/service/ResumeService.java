package com.jobassistant.service;

import com.jobassistant.dto.ResumeRequest;
import com.jobassistant.dto.ResumeResponse;
import com.jobassistant.entity.Resume;
import com.jobassistant.entity.User;
import com.jobassistant.repository.ResumeRepository;
import com.jobassistant.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class ResumeService {

    private final ResumeRepository resumeRepo;
    private final CurrentUserService currentUserService;
    private final UserRepository userRepository;
    @org.springframework.beans.factory.annotation.Autowired private ResumeDeletionGuard deletionGuard;
    @org.springframework.beans.factory.annotation.Autowired private OriginalResumePdf originalPdfs;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;

    public ResumeService(ResumeRepository resumeRepo, CurrentUserService currentUserService,
                         UserRepository userRepository) {
        this.resumeRepo = resumeRepo;
        this.currentUserService = currentUserService;
        this.userRepository = userRepository;
    }

    @Transactional
    public ResumeResponse create(ResumeRequest req) {
        Long userId = currentUserService.getCurrentUserId();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        if (req.getTitle() == null || req.getTitle().isBlank()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Title is required");
        }
        Resume r = Resume.builder()
                .user(user)
                .title(req.getTitle())
                .content(req.getContent())
                .isBase(true)
                .build();
        applySource(r,req);
        Resume saved = resumeRepo.saveAndFlush(r);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ResumeResponse> listForUser() {
        Long userId = currentUserService.getCurrentUserId();
        return resumeRepo.findByUserId(userId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public ResumeResponse importPdf(org.springframework.web.multipart.MultipartFile file,String title){
        var source=new ResumeTextExtractor().read(file);
        if(title==null||title.isBlank())title=file.getOriginalFilename().replaceAll("(?i)\\.pdf$","");
        if(title.isBlank()||title.length()>255)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Use a resume title between 1 and 255 characters.");
        var request=new ResumeRequest();request.setTitle(title);request.setContent(source.content());
        var created=create(request);var saved=resumeRepo.findById(created.getId()).orElseThrow();
        saved.setOriginalPdfContentHash(OriginalResumePdf.hash(source.content()));saved.setOriginalPdfSha256(OriginalResumePdf.hash(source.bytes()));saved.setOriginalPdfPages(source.pages());
        resumeRepo.saveAndFlush(saved);originalPdfs.store(saved.getId(),source.bytes());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ResumeResponse getById(Long id) {
        Long userId = currentUserService.getCurrentUserId();
        Resume r = resumeRepo.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found"));
        // An export reads twice in one web request; OpenEntityManagerInView can retain the first snapshot.
        if(entityManager!=null)try{entityManager.refresh(r);}catch(jakarta.persistence.EntityNotFoundException deleted){throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found");}
        if (r.getUser() == null || !r.getUser().getId().equals(userId)) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found");
        }
        return toResponse(r);
    }

    @Transactional
    public ResumeResponse update(Long id, ResumeRequest req) {
        Long userId = currentUserService.getCurrentUserId();
        Resume r = resumeRepo.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found"));
        if (r.getUser() == null || !r.getUser().getId().equals(userId)) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found");
        }
        if(req.getRevision()==null || !java.util.Objects.equals(req.getRevision(),r.getRevision()))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"This original changed in another session. Reopen it before saving; your edits have not been applied.");
        if (req.getTitle() != null && !req.getTitle().isBlank()) {
            r.setTitle(req.getTitle());
        }
        if (req.getContent() != null) {
            r.setContent(req.getContent());
        }
        applySource(r,req);
        Resume saved = resumeRepo.saveAndFlush(r);
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Long userId = currentUserService.getCurrentUserId();
        userRepository.findForApplicationCreation(userId);
        Resume r = resumeRepo.findById(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found"));
        if (r.getUser() == null || !r.getUser().getId().equals(userId)) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Resume not found");
        }
        if(deletionGuard!=null)deletionGuard.check(id);
        try {resumeRepo.delete(r);resumeRepo.flush();}
        catch(org.springframework.dao.DataIntegrityViolationException e) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"This original is used by saved documents. Keep it, or delete the dependent versions first. Nothing was deleted.");
        }
    }

    private void applySource(Resume resume, ResumeRequest request) {
        if(request.getDesign()!=null){
            if("LATEX".equals(request.getFormat())||"LATEX".equals(resume.getFormat()))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Keep the original LaTeX template. Create a separate structured resume instead.");
            var design=request.getDesign().checked();
            resume.setDesignSource(design.json());resume.setContent(design.text());resume.setFormat("TEXT");resume.setLatexSource(null);return;
        }
        resume.setDesignSource(null); // Plain-text edits cannot leave an obsolete structured preview attached.
        if("LATEX".equals(request.getFormat())) {
            String source=request.getLatexSource();
            if(source==null||!LatexTemplate.looksLikeTex(source))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Provide the complete original .tex source.");
            String extracted=LatexTemplate.extract(source);
            if(extracted.isBlank())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"The LaTeX document contains no readable resume text.");
            if(extracted.length()>100_000)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"The LaTeX document contains more than 100,000 characters of resume text.");
            resume.setContent(extracted);resume.setLatexSource(source);resume.setFormat("LATEX");
        } else {
            if("LATEX".equals(resume.getFormat()))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Preserve the original LaTeX template. Import another original to change formats.");
            resume.setFormat("TEXT");resume.setLatexSource(null);
        }
    }

    private ResumeResponse toResponse(Resume r) {
        ResumeResponse response=new ResumeResponse(r.getId(), r.getTitle(), r.getContent(), r.getIsBase());
        response.setFormat(r.getFormat());response.setLatexSource(r.getLatexSource());
        response.setDesign(ResumeDesign.parse(r.getDesignSource()));
        boolean retained="TEXT".equals(r.getFormat())&&r.getDesignSource()==null&&r.getOriginalPdfContentHash()!=null&&r.getOriginalPdfContentHash().equals(OriginalResumePdf.hash(r.getContent()));
        response.setOriginalPdfAvailable(retained);response.setOriginalPdfPages(retained?r.getOriginalPdfPages():null);
        response.setRevision(r.getRevision()); return response;
    }
}
