package com.jobassistant.service;

import com.jobassistant.entity.WorkspaceItem;
import jakarta.validation.constraints.*;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.concurrent.Semaphore;

@Service
public class ResumeDraftService {
    public enum Method { LOCAL, AI }
    public record Request(@NotBlank @Size(max=255) String title, @NotBlank @Size(min=30,max=30000) String jobDescription,
                          @NotNull Method method, boolean consent) {}
    public record Result(WorkspaceService.ItemResponse draft,String explanation,String warning) {}
    private final ResumeService resumes;
    private final WorkspaceService workspace;
    private final ResumeAiRanker ai;
    private final CurrentUserService current;
    private final Semaphore capacity=new Semaphore(2);
    private final Map<Long,Long> recent=new LinkedHashMap<>();
    public ResumeDraftService(ResumeService resumes,WorkspaceService workspace,ResumeAiRanker ai,CurrentUserService current) {
        this.resumes=resumes;this.workspace=workspace;this.ai=ai;this.current=current;
    }
    public Result generate(Long id,Request request) {
        var original=resumes.getById(id); // Ownership checked before any provider call.
        String text=original.getContent();
        if(text==null || text.isBlank())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Save a non-empty original resume first.");
        if(text.length()>100000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Original resume exceeds 100,000 characters.");
        String description=JobText.cleanHtml(request.jobDescription());
        if(description.length()<30)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Paste at least 30 characters of job requirements.");
        boolean useAi=request.method()==Method.AI;
        if(useAi && !request.consent())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Confirm sending your complete resume text and the job description to Groq before using AI.");
        String generationKey = OriginalResumePdf.hash(id + "\n" + original.getRevision() + "\n"
            + request.method() + "\n" + request.title().trim().length() + ":" + request.title().trim() + description);
        var previous = workspace.generatedDraft(generationKey);
        if (previous.isPresent()) return new Result(previous.get(), "Opened the existing draft for this request.", null);
        ResumeRevision.Plan plan;
        if(useAi) {
            if(!ai.available())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"AI is not configured. Use local tailoring while setting up Groq.");
            if(text.length()+description.length()>24000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"AI input is limited to 24,000 characters. Use a shorter original or job description, or local tailoring.");
            if(!capacity.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"AI tailoring is busy. Try again shortly.");
            try {
                throttle();
                plan=ai.improve(text,description);
            } finally {capacity.release();}
        } else plan=ResumeRevision.local(text,description);
        var applied=ResumeRevision.apply(text,plan,!"LATEX".equals(original.getFormat()));
        String tailored=applied.text();
        if("LATEX".equals(original.getFormat())) {
            String[] before=text.split("\\R",-1),after=tailored.split("\\R",-1);String[] accepted=before.clone();
            for(int i=0;i<after.length;i++)if(!before[i].equals(after[i])){
                accepted[i]=after[i];
                try {LatexTemplate.apply(original.getLatexSource(),text,String.join("\n",accepted));}
                catch(ResponseStatusException e){accepted[i]=before[i];applied.notes().add("Kept line "+(i+1)+" to preserve its LaTeX formatting.");}
            }
            tailored=String.join("\n",accepted);
        }
        if(useAi){
            var savedLines=new HashSet<>(Arrays.asList(tailored.split("\\R",-1)));
            if(plan.edits().stream().noneMatch(edit->plan.verifiedIds().contains(edit.id())&&savedLines.contains(edit.text())))
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,"The reviewed AI rewrites could not be retained by the document's evidence or template checks. No duplicate draft was saved. Review the original formatting before retrying.");
        }
        if(tailored.equals(text.replace("\r\n","\n")))throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
            "No supported improvements were found. Your original is unchanged; no duplicate draft was saved. Local mode can clarify and prioritize existing evidence. Add factual detail to the original or use AI for contextual rewriting.");
        var draft=workspace.saveGeneratedDraft(new WorkspaceService.ItemRequest(WorkspaceItem.Kind.RESUME_VERSION,
            request.title(),tailored,null,id,null,description,text,original.getRevision()),generationKey);
        var analysis=ResumeReview.compare(text,tailored,description);
        String explanation=(useAi?plan.verifiedIds().size()+" contextual rewrites passed a separate evidence review; "+(plan.edits().size()-plan.verifiedIds().size())+" deterministic clarity edits supplemented untouched lines.":"Local evidence optimization.")+" "+analysis.changes().size()+" changed lines saved for review. "
            +String.join(" ",applied.notes())+" Reordering and clearer wording do not automatically raise relevance. Review every factual claim before approval.";
        return new Result(draft,explanation,plan.warnings().isEmpty()?null:String.join(" ",plan.warnings()));
    }
    private synchronized void throttle() {
        long now=System.currentTimeMillis();Long user=current.getCurrentUserId();
        recent.entrySet().removeIf(e->now-e.getValue()>60000);
        if(recent.containsKey(user) && now-recent.get(user)<15000)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Wait 15 seconds between AI requests.");
        if(recent.size()>=2000)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"AI tailoring is busy. Try again later.");
        recent.put(user,now);
    }
}
