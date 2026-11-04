package com.jobassistant.service;
import com.jobassistant.ai.ResumeTailoringResult;
import com.jobassistant.entity.Job;
import java.util.*;
import java.util.regex.Pattern;

/** Legacy job-selected endpoint uses the same evidence-checked editor as Resume Studio. */
final class LocalResumeTailor {
    private LocalResumeTailor() {}
    static ResumeTailoringResult build(String original, Job job) {
        List<String> skills=job.getJobSkills().stream().map(s->s.getSkill_name()).filter(Objects::nonNull).distinct().toList();
        String description=JobText.cleanHtml(Objects.toString(job.getDescription(),"")+" "+Objects.toString(job.getTitle(),"")+" "+String.join(" ",skills));
        String proposed=ResumeRevision.apply(original,ResumeRevision.local(original,description),true).text();
        List<String> covered=skills.stream().filter(s->contains(original,s)).toList();
        List<String> missing=skills.stream().filter(s->!contains(original,s)).toList();
        String explanation="Local evidence-based draft for "+job.getTitle()+". "+(proposed.equals(original.replace("\r\n","\n"))?"No supported changes were needed. ":"Supported wording and evidence ordering were refined for the role. ")+
            "No experience, skills, dates, or qualifications were added or removed. Evidenced keywords: "+(covered.isEmpty()?"none detected":String.join(", ",covered))+". Review against the role: "+(missing.isEmpty()?"all listed keywords found":String.join(", ",missing))+". Keyword presence is not proof of proficiency. Save and review before using this version.";
        return ResumeTailoringResult.builder().originalResume(original).tailoredResume(proposed).diffExplanation(explanation).approved(false).build();
    }
    static boolean contains(String text,String skill){return Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(ResumeTerminology.canonical(skill))+"(?![\\p{L}\\p{N}])",Pattern.CASE_INSENSITIVE).matcher(ResumeTerminology.canonical(text)).find();}
}
