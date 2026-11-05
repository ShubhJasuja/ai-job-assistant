package com.jobassistant.service;

import java.util.*;

/** Versioned, deterministic evidence comparison. It is not an ATS or hiring prediction. */
public final class ResumeReview {
    public record Change(String type,int line,String before,String after) {}
    public record Analysis(Integer originalScore,Integer tailoredScore,Integer improvement,String algorithm,String explanation,
                           List<String> requiredTerms,List<String> preferredTerms,List<String> unsupportedTerms,List<Change> changes,int unchangedLines,
                           List<String> matchedTerms,List<String> missingTerms) {}
    private record Requirements(Set<String> required,Set<String> preferred,Set<String> literal,List<Set<String>> clauses) {}
    private static final Set<String> NOISE=Set.of("experience","skill","knowledge","ability","strong","excellent","proficiency","proficient","familiarity","familiar","understanding","year","work","working","team","join","good","relevant","minimum","etc","opportunity","successful","applicant","about","description","job","overview","qualification","need","needed");
    private ResumeReview() {}
    public static Analysis compare(String original,String tailored,String jd) {
        original=original==null?"":original;tailored=tailored==null?"":tailored;
        Requirements r=requirements(jd==null?"":jd);List<Change> changes=new ArrayList<>();
        String[] a=original.split("\\R",-1), b=tailored.split("\\R",-1);int unchanged=0;
        Map<Integer,Integer> sourceLines=sourceLines(a,b);
        for(int i=0;i<Math.max(a.length,b.length);i++) {
            String positional=i<a.length?a[i]:"",after=i<b.length?b[i]:"";
            if(positional.equals(after)){unchanged++;continue;}
            int source=sourceLines.getOrDefault(i,i);String before=source<a.length?a[source]:"";
            String type=after.isEmpty()?"Removed":before.isEmpty()?"Added":source!=i?(before.equals(after)?"Reordered":"Reordered and reworded"):"Reworded";
            changes.add(new Change(type,i+1,before,after));
        }
        Set<String> support=ResumeRevision.concepts(original);
        // New prose is not automatically a new qualification. Score only original evidence;
        // flag newly introduced recognized skills separately from grammar and paraphrases.
        var skills=new JobSkillNormalizer();Set<String> newConcepts=new LinkedHashSet<>(skills.normalize(List.of(),"",ResumeTerminology.canonical(tailored)));
        newConcepts.removeAll(skills.normalize(List.of(),"",ResumeTerminology.canonical(original)));
        List<String> unsupported=newConcepts.stream().sorted().toList();
        Set<String> all=new LinkedHashSet<>(r.required);all.addAll(r.preferred);
        List<String> matched=all.stream().filter(support::contains).toList(),missing=all.stream().filter(term->!support.contains(term)).toList();
        String reason="Required concept coverage 30%, preferred coverage 15% (combined 45% when none are marked preferred), requirement context within statements 35%, exact evidenced job terminology 15%, binary concept similarity 5%. Equivalent spellings are normalized for evidence. Reordering alone earns no points and repetition earns no extra credit. Both texts are scored against the original evidence. New recognized skills are flagged. This lexical estimate cannot verify every claim. Review remains necessary.";
        if(original.isBlank()||r.required.isEmpty()||!unsupported.isEmpty())return new Analysis(null,null,null,"relevance-v5",(!unsupported.isEmpty()?"Comparison unavailable: the edited version contains terms not evidenced by the original. Add verified facts to the original before regenerating. ":"Comparison unavailable: insufficient resume or job-description information. ")+reason,r.required.stream().toList(),r.preferred.stream().toList(),unsupported,changes,unchanged,matched,missing);
        int before=score(original,r,support),after=score(tailored,r,support);
        return new Analysis(before,after,after-before,"relevance-v5",(changes.isEmpty()?"No content changes. ":after==before?"Wording changed without increasing measured relevance. ":after>before?"Existing evidence better explains requirement context or uses the job's equivalent terminology. ":"Measured evidence relevance decreased. ")+reason+" Missing evidence was not added. Internal estimate only; not an ATS score, interview probability or employment guarantee.",r.required.stream().toList(),r.preferred.stream().toList(),unsupported,changes,unchanged,matched,missing);
    }
    private static Set<String> facts(String text){Set<String> words=ResumeRevision.concepts(text.replaceAll("(?i)\\bin order to\\b","to"));words.remove("responsible");return words;}
    static Set<String> requirementConcepts(String jd){Requirements r=requirements(jd);Set<String> all=new LinkedHashSet<>(r.required);all.addAll(r.preferred);return all;}
    private static Set<String> significant(Set<String> words){words.removeAll(NOISE);return words;}
    private static Requirements requirements(String jd) {
        Set<String> required=new LinkedHashSet<>(),preferred=new LinkedHashSet<>(),literal=new LinkedHashSet<>();List<Set<String>> clauses=new ArrayList<>();boolean optional=false;
        boolean excluded=jd.lines().anyMatch(line->line.strip().matches("(?i)(requirements|responsibilities|qualifications|what you.ll (?:do|need)|must have)\\b.*"));
        for(String chunk:jd.split("\\R|;|\\.(?:\\s+|$)")) {
            String lower=chunk.toLowerCase(Locale.ROOT);
            if(lower.matches("\\s*(?:about us|about (?:the |our )?company|benefits|perks|equal opportunity|how to apply)\\s*:?\\s*")){excluded=true;continue;}
            if(lower.matches(".*\\b(requirements|responsibilities|qualifications|what you.ll (?:do|need)|must have|preferred|nice to have)\\b.*"))excluded=false;
            if(excluded)continue;
            if(lower.matches(".*\\b(preferred|desirable|nice to have|bonus)\\b.*"))optional=true;
            else if(lower.matches(".*\\b(required|requirements|must|responsibilities)\\b.*"))optional=false;
            var terms=significant(ResumeRevision.concepts(chunk));
            (optional?preferred:required).addAll(terms);if(!terms.isEmpty())clauses.add(Set.copyOf(terms));
            literal.addAll(significant(ResumeRevision.literalConcepts(chunk)));
        }
        preferred.removeAll(required);if(required.isEmpty()){required.addAll(preferred);preferred.clear();}
        return new Requirements(required,preferred,literal,clauses);
    }
    private static double context(String text,Requirements r,Set<String> support){
        List<Set<String>> statements=ResumeRevision.units(text).stream().map(unit->{var words=ResumeRevision.concepts(unit.text());words.retainAll(support);return words;}).toList();
        // Assess each actual requirement independently. Duplicate terms or clauses earn nothing extra.
        return r.clauses().stream().distinct().mapToDouble(requirement->statements.stream().mapToDouble(words->coverage(words,requirement)).max().orElse(0)).average().orElse(0);
    }
    private static Map<Integer,Integer> sourceLines(String[] original,String[] proposed){
        Map<Integer,Integer> result=new HashMap<>();
        if(original.length!=proposed.length)return result;
        Set<Integer> editable=new HashSet<>(ResumeRevision.units(String.join("\n",original)).stream().map(ResumeEvidenceOrder.Bullet::id).toList());
        for(int start=0;start<original.length;){
            if(!editable.contains(start)){start++;continue;}
            int end=start+1;while(end<original.length&&editable.contains(end))end++;
            // Bound matching work; large blocks retain a conservative positional comparison.
            if(end-start>200){start=end;continue;}
            Set<Integer> used=new HashSet<>();
            for(int target=start;target<end;target++)for(int source=start;source<end;source++)
                if(!used.contains(source)&&original[source].equals(proposed[target])){result.put(target,source);used.add(source);break;}
            List<double[]> candidates=new ArrayList<>();Map<Integer,Set<String>> originalFacts=new HashMap<>(),proposedFacts=new HashMap<>();
            for(int line=start;line<end;line++){originalFacts.put(line,facts(original[line]));proposedFacts.put(line,facts(proposed[line]));}
            for(int target=start;target<end;target++)if(!result.containsKey(target))for(int source=start;source<end;source++)if(!used.contains(source)){
                if(!ResumeRevision.numbers(original[source]).equals(ResumeRevision.numbers(proposed[target])))continue;
                Set<String> a=new HashSet<>(originalFacts.get(source)),b=proposedFacts.get(target),union=new HashSet<>(a);union.addAll(b);a.retainAll(b);
                double similarity=a.size()/(double)Math.max(1,union.size());
                if(similarity>=.3)candidates.add(new double[]{target,source,similarity});
            }
            candidates.sort(Comparator.comparingDouble((double[] pair)->pair[2]).reversed());
            for(var pair:candidates){int target=(int)pair[0],source=(int)pair[1];if(!result.containsKey(target)&&used.add(source))result.put(target,source);}
            start=end;
        }
        return result;
    }
    private static double coverage(Set<String> words,Set<String> required) {return required.isEmpty()?0:required.stream().filter(words::contains).count()/(double)required.size();}
    private static int score(String text,Requirements r,Set<String> support) {
        Set<String> words=ResumeRevision.concepts(text);words.retainAll(support);Set<String> all=new LinkedHashSet<>(r.required);all.addAll(r.preferred);
        double coverage=coverage(words,r.required)*(r.preferred.isEmpty()?45:30)+coverage(words,r.preferred)*15;
        long overlap=all.stream().filter(words::contains).count();double similarity=overlap/Math.sqrt(Math.max(1,words.size())*(double)Math.max(1,all.size()));
        Set<String> exactTerms=ResumeRevision.literalConcepts(text);
        exactTerms.removeIf(term -> !support.containsAll(ResumeRevision.concepts(term)));
        double exact=coverage(exactTerms,r.literal);
        return (int)Math.round(Math.min(100,coverage+15*exact+5*similarity+35*context(text,r,support)));
    }
}
