package com.jobassistant.service;

import java.util.*;

/** Versioned, deterministic evidence comparison. It is not an ATS or hiring prediction. */
public final class ResumeReview {
    public record Change(String type,int line,String before,String after) {}
    public record Analysis(Integer originalScore,Integer tailoredScore,Integer improvement,String algorithm,String explanation,
                           List<String> requiredTerms,List<String> preferredTerms,List<String> unsupportedTerms,List<Change> changes,int unchangedLines) {}
    private record Requirements(Set<String> required,Set<String> preferred) {}
    private ResumeReview() {}
    public static Analysis compare(String original,String tailored,String jd) {
        original=original==null?"":original;tailored=tailored==null?"":tailored;
        Requirements r=requirements(jd==null?"":jd);List<Change> changes=new ArrayList<>();
        String[] a=original.split("\\R",-1), b=tailored.split("\\R",-1);int unchanged=0;
        Set<String> oldLines=new HashSet<>(Arrays.asList(a)),newLines=new HashSet<>(Arrays.asList(b));
        for(int i=0;i<Math.max(a.length,b.length);i++) {
            String before=i<a.length?a[i]:"",after=i<b.length?b[i]:"";
            if(before.equals(after)){unchanged++;continue;}
            String type=oldLines.contains(after)&&newLines.contains(before)?"Reordered":after.isEmpty()?"Removed":before.isEmpty()?"Added":"Reworded";
            changes.add(new Change(type,i+1,before,after));
        }
        Set<String> support=ResumeRevision.concepts(original),newConcepts=ResumeRevision.concepts(tailored);newConcepts.removeAll(support);
        List<String> unsupported=newConcepts.stream().sorted().toList();
        String reason="Required concept coverage 45%, preferred coverage 15% (combined 60% when none are marked preferred), experience/project evidence prominence 25%, binary concept similarity 15%. Synonym normalization approximates semantic overlap; no embedding model is used. Each concept earns its strongest evidence-position weight once; later repetition neither adds credit nor reduces it. Same weights and original-evidence vocabulary are used for both texts.";
        if(original.isBlank()||r.required.isEmpty()||!unsupported.isEmpty())return new Analysis(null,null,null,"relevance-v2",(!unsupported.isEmpty()?"Comparison unavailable: the edited version contains terms not evidenced by the original. Add verified facts to the original before regenerating. ":"Comparison unavailable: insufficient resume or job-description information. ")+reason,r.required.stream().toList(),r.preferred.stream().toList(),unsupported,changes,unchanged);
        int before=score(original,r,support),after=score(tailored,r,support);
        return new Analysis(before,after,after-before,"relevance-v2",(changes.isEmpty()?"No content changes. ":after==before?"Wording changed without increasing measured relevance. ":after>before?"Existing relevant evidence is more prominent. ":"Measured evidence relevance decreased. ")+reason+" Internal estimate only; not an ATS score, interview probability or employment guarantee.",r.required.stream().toList(),r.preferred.stream().toList(),unsupported,changes,unchanged);
    }
    private static Requirements requirements(String jd) {
        Set<String> required=new LinkedHashSet<>(),preferred=new LinkedHashSet<>();boolean optional=false;
        for(String chunk:jd.split("\\R|;|\\.(?:\\s+|$)")) {
            String lower=chunk.toLowerCase(Locale.ROOT);
            if(lower.matches(".*\\b(preferred|desirable|nice to have|bonus)\\b.*"))optional=true;
            else if(lower.matches(".*\\b(required|requirements|must|responsibilities)\\b.*"))optional=false;
            (optional?preferred:required).addAll(ResumeRevision.concepts(chunk));
        }
        preferred.removeAll(required);if(required.isEmpty()){required.addAll(preferred);preferred.clear();}
        return new Requirements(required,preferred);
    }
    private static double coverage(Set<String> words,Set<String> required) {return required.isEmpty()?0:required.stream().filter(words::contains).count()/(double)required.size();}
    private static int score(String text,Requirements r,Set<String> support) {
        Set<String> words=ResumeRevision.concepts(text);words.retainAll(support);Set<String> all=new LinkedHashSet<>(r.required);all.addAll(r.preferred);
        double coverage=coverage(words,r.required)*(r.preferred.isEmpty()?60:45)+coverage(words,r.preferred)*15;
        // Each concept earns prominence once; repeating a keyword cannot increase this component.
        Map<String,Double> prominence=new HashMap<>();int groupPosition=0;
        for(String line:text.split("\\R")) {
            if(!ResumeRevision.editable(line)){groupPosition=0;continue;}
            double weight=1.0/(1+0.15*groupPosition++);
            for(String term:ResumeRevision.concepts(line))if(support.contains(term))prominence.merge(term,weight,Math::max);
        }
        double evidence=all.stream().mapToDouble(t->prominence.getOrDefault(t,0.0)).sum()/Math.max(1,all.size());
        long overlap=all.stream().filter(words::contains).count();double similarity=overlap/Math.sqrt(Math.max(1,words.size())*(double)Math.max(1,all.size()));
        return (int)Math.round(Math.min(100,coverage+25*evidence+15*similarity));
    }
}
