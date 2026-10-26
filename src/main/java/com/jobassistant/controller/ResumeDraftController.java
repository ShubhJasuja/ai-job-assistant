package com.jobassistant.controller;

import com.jobassistant.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/resume-studio")
public class ResumeDraftController {
    private final ResumeDraftService drafts;
    private final ResumeAiRanker ai;
    private final ResumePdfService pdf;
    public ResumeDraftController(ResumeDraftService drafts,ResumeAiRanker ai,ResumePdfService pdf){this.drafts=drafts;this.ai=ai;this.pdf=pdf;}
    @GetMapping("/capabilities") public Map<String,Object> capabilities(){return Map.of("aiAvailable",ai.available(),"pdfAvailable",pdf.enabled(),"provider","Groq","model",ai.model());}
    @PostMapping("/{resumeId}/tailor") public ResumeDraftService.Result tailor(@PathVariable Long resumeId,@Valid @RequestBody ResumeDraftService.Request request){return drafts.generate(resumeId,request);}
}
