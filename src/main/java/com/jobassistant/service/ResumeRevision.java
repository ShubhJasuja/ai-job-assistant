package com.jobassistant.service;

import java.util.*;
import java.util.regex.*;

/** Deterministic lexical facts guard and conservative copy edits; never supplies missing experience. */
public final class ResumeRevision {
    private ResumeRevision() {}
    static final Set<String> STOP=Set.of("a","an","the","and","or","to","of","in","on","for","with","using","by","as","at","from","that","which","is","are","was","were","be","been","have","has","had","this","these","their","our","your","you","we","will","would","should","must","can","may","it","its","into","through","across","including","such","than","then","also","within","per","based","role","candidate","required","preferred","requirements","responsibilities","looking","seeking");
    private static final Map<String,String> ALIASES=Map.ofEntries(Map.entry("created","develop"),Map.entry("developed","develop"),Map.entry("built","develop"),Map.entry("building","develop"),Map.entry("developing","develop"),Map.entry("development","develop"),Map.entry("implemented","implement"),Map.entry("implementation","implement"),Map.entry("managed","manage"),Map.entry("managing","manage"),Map.entry("management","manage"),Map.entry("utilized","use"),Map.entry("used","use"),Map.entry("utilizing","use"),Map.entry("improved","improve"),Map.entry("improving","improve"),Map.entry("improvement","improve"),Map.entry("collaborated","collaborate"),Map.entry("collaboration","collaborate"),Map.entry("supported","support"),Map.entry("supporting","support"),Map.entry("assisted","assist"),Map.entry("assisting","assist"),Map.entry("postgres","postgresql"),Map.entry("reactjs","react"),Map.entry("react.js","react"),Map.entry("nodejs","node.js"),Map.entry("multithreaded","multithreading"),Map.entry("concurrently","concurrent"));
    public record Edit(int id,String text,List<Integer> evidenceIds) {}
    public record Plan(List<Integer> order,List<Edit> edits) {}
    public record Applied(String text,List<String> notes) {}
    public static Set<String> concepts(String text) {
        Set<String> result=new LinkedHashSet<>();
        Matcher m=Pattern.compile("[\\p{L}\\p{N}]+(?:\\.[\\p{L}\\p{N}]+)*(?:[+#]+)?").matcher(text.toLowerCase(Locale.ROOT));
        while(m.find()){String word=m.group();if(STOP.contains(word)||word.length()<2)continue;String v=ALIASES.getOrDefault(word,word);if(!ALIASES.containsKey(word)&&v.matches("[a-z]+")&&v.endsWith("s")&&!v.endsWith("ss")&&v.length()>4)v=v.substring(0,v.length()-1);result.add(v);}
        return result;
    }
    static boolean editable(String line) {
        return ResumeEvidenceOrder.isBullet(line) || line.stripLeading().matches("(?i)(created|developed|built|implemented|managed|worked|helped|utilized|used|responsible|collaborated|assisted|supported|improved|designed|maintained|prepared)\\b.{15,}");
    }
    static List<ResumeEvidenceOrder.Bullet> units(String text) {
        List<ResumeEvidenceOrder.Bullet> units=new ArrayList<>();String[] lines=text.split("\\R",-1);
        for(int i=0;i<lines.length;i++)if(editable(lines[i]))units.add(new ResumeEvidenceOrder.Bullet(i,lines[i]));return units;
    }
    static Plan local(String original,String jd) {
        Set<String> required=concepts(jd);List<Edit> edits=new ArrayList<>();
        for(var unit:units(original)) {
            if(Collections.disjoint(required,concepts(unit.text())))continue;
            String proposed=unit.text().replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Created\\b","$1Developed")
                .replaceAll("(?i)\\butilized\\b","used").replaceAll("(?i)\\bin order to\\b","to")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Was responsible for managing\\b","$1Managed")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Was responsible for developing\\b","$1Developed");
            if(!proposed.equals(unit.text()))edits.add(new Edit(unit.id(),proposed,List.of(unit.id())));
        }
        return new Plan(ResumeEvidenceOrder.localOrder(original,jd),edits);
    }
    static Applied apply(String original,Plan plan,boolean allowReorder) {
        if(plan==null||plan.edits()==null||plan.order()==null)throw invalid();
        ResumeEvidenceOrder.apply(original,plan.order());
        String[] lines=original.split("\\R",-1), changed=lines.clone();Set<Integer> seen=new HashSet<>();List<String> notes=new ArrayList<>();
        for(Edit edit:plan.edits()) {
            if(edit==null||edit.id()<0||edit.id()>=lines.length||!seen.add(edit.id())||!editable(lines[edit.id()])||edit.text()==null||edit.text().contains("\n")||edit.text().contains("\r"))throw invalid();
            String before=lines[edit.id()], after=edit.text();
            Set<String> supported=new HashSet<>(concepts(before));
            if(edit.evidenceIds()==null || !edit.evidenceIds().contains(edit.id()))throw invalid();
            for(Integer evidence:edit.evidenceIds()) {
                if(evidence==null || evidence<0 || evidence>=lines.length || !sameGroup(lines,edit.id(),evidence))throw invalid();
                supported.addAll(concepts(lines[evidence]));
            }
            Set<String> actual=concepts(after), originalFacts=concepts(before);
            originalFacts.removeAll(Set.of("responsible","order"));
            boolean safe=actual.containsAll(originalFacts)&&supported.containsAll(actual)
                && numbers(before).equals(numbers(after))&&negation(before).equals(negation(after))
                && after.length()<=before.length()*1.3+24 && prefix(before).equals(prefix(after));
            if(!safe){notes.add("Kept line "+(edit.id()+1)+": proposed wording could not pass the supporting-evidence checks.");continue;}
            changed[edit.id()]=after;
        }
        String result=String.join("\n",changed);
        if(allowReorder && plan.order()!=null)result=ResumeEvidenceOrder.apply(result,plan.order());
        return new Applied(result,notes);
    }
    private static String prefix(String s){var m=Pattern.compile("^\\s*(?:[-*•▪●]|\\d+[.)])?\\s*").matcher(s);return m.find()?m.group():"";}
    private static boolean sameGroup(String[] lines,int a,int b){for(int i=Math.min(a,b);i<=Math.max(a,b);i++)if(!editable(lines[i]))return false;return true;}
    private static Set<String> numbers(String s){Set<String> r=new HashSet<>();var m=Pattern.compile("\\d+(?:[.,]\\d+)*%?").matcher(s);while(m.find())r.add(m.group());return r;}
    private static Set<String> negation(String s){Set<String> r=new HashSet<>();var m=Pattern.compile("(?i)\\b(no|not|never|without)\\b").matcher(s);while(m.find())r.add(m.group().toLowerCase(Locale.ROOT));return r;}
    private static org.springframework.web.server.ResponseStatusException invalid(){return new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY,"The AI edit structure was invalid. No draft was saved; retry or use local tailoring.");}
}
