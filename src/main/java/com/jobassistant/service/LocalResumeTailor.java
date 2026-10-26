package com.jobassistant.service;
import com.jobassistant.ai.ResumeTailoringResult;
import com.jobassistant.entity.Job;
import java.util.*;
import java.util.regex.Pattern;

/** Reorders existing bullet points within their section. Never writes new candidate claims. */
final class LocalResumeTailor {
    private LocalResumeTailor() {}
    static ResumeTailoringResult build(String original, Job job) {
        List<String> skills=job.getJobSkills().stream().map(s->s.getSkill_name()).filter(Objects::nonNull).distinct().toList();
        List<String> lines=new ArrayList<>(Arrays.asList(original.split("\\R",-1)));
        for(int i=0;i<lines.size();) {
            if(!bullet(lines.get(i))){i++;continue;}
            int end=i+1;while(end<lines.size()&&bullet(lines.get(end)))end++;
            lines.subList(i,end).sort(Comparator.comparingInt((String line)->relevance(line,skills)).reversed());
            i=end;
        }
        String proposed=String.join("\n",lines);
        List<String> covered=skills.stream().filter(s->contains(original,s)).toList();
        List<String> missing=skills.stream().filter(s->!contains(original,s)).toList();
        String explanation="Local evidence-based draft for "+job.getTitle()+". "+(proposed.equals(original.replace("\r\n","\n"))?"No bullet order changes were needed. ":"Relevant existing bullets were moved first within their sections. ")+
            "No experience, skills, dates, or qualifications were added or removed. Evidenced keywords: "+(covered.isEmpty()?"none detected":String.join(", ",covered))+". Review against the role: "+(missing.isEmpty()?"all listed keywords found":String.join(", ",missing))+". Keyword presence is not proof of proficiency. Save and review before using this version.";
        return ResumeTailoringResult.builder().originalResume(original).tailoredResume(proposed).diffExplanation(explanation).approved(false).build();
    }
    private static boolean bullet(String line){return line.stripLeading().matches("(?:[-*•]|\\d+[.)])\\s+.+");}
    private static int relevance(String line,List<String> skills){return (int)skills.stream().filter(s->contains(line,s)).count();}
    static boolean contains(String text,String skill){return Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(skill)+"(?![\\p{L}\\p{N}])",Pattern.CASE_INSENSITIVE).matcher(text).find();}
}
