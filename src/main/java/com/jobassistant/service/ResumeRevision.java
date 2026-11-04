package com.jobassistant.service;

import java.util.*;
import java.util.regex.*;

/** Deterministic lexical facts guard and conservative copy edits; never supplies missing experience. */
public final class ResumeRevision {
    private ResumeRevision() {}
    static final Set<String> STOP=Set.of("a","an","the","and","or","to","of","in","on","for","with","using","by","as","at","from","that","which","is","are","was","were","be","been","have","has","had","this","these","their","our","your","you","we","will","would","should","must","can","may","it","its","into","through","across","including","such","than","then","also","within","per","while","during","my","based","role","candidate","required","preferred","requirements","responsibilities","looking","seeking");
    private static final Map<String,String> ALIASES=Map.ofEntries(Map.entry("build","develop"),Map.entry("create","develop"),Map.entry("creates","develop"),Map.entry("creating","develop"),Map.entry("designed","design"),Map.entry("designing","design"),Map.entry("tested","test"),Map.entry("testing","test"),Map.entry("wrote","write"),Map.entry("written","write"),Map.entry("analyzed","analyze"),Map.entry("analysed","analyze"),Map.entry("analyzing","analyze"),Map.entry("maintained","maintain"),Map.entry("maintaining","maintain"),Map.entry("utilize","use"),Map.entry("created","develop"),Map.entry("developed","develop"),Map.entry("built","develop"),Map.entry("building","develop"),Map.entry("developing","develop"),Map.entry("development","develop"),Map.entry("implemented","implement"),Map.entry("implementation","implement"),Map.entry("managed","manage"),Map.entry("managing","manage"),Map.entry("management","manage"),Map.entry("utilized","use"),Map.entry("used","use"),Map.entry("utilizing","use"),Map.entry("improved","improve"),Map.entry("improving","improve"),Map.entry("improvement","improve"),Map.entry("collaborated","collaborate"),Map.entry("collaboration","collaborate"),Map.entry("supported","support"),Map.entry("supporting","support"),Map.entry("assisted","assist"),Map.entry("assisting","assist"),Map.entry("postgres","postgresql"),Map.entry("reactjs","react"),Map.entry("react.js","react"),Map.entry("nodejs","node.js"),Map.entry("multithreaded","multithreading"),Map.entry("concurrently","concurrent"),Map.entry("concurrency","concurrent"));
    public record Edit(int id,String text,List<Integer> evidenceIds) {}
    public record Plan(List<Integer> order,List<Edit> edits,
                       @com.fasterxml.jackson.annotation.JsonIgnore Set<Integer> verifiedIds,
                       @com.fasterxml.jackson.annotation.JsonIgnore List<String> warnings) {
        public Plan(List<Integer> order,List<Edit> edits){this(order,edits,Set.of(),List.of());}
        public Plan(List<Integer> order,List<Edit> edits,Set<Integer> verifiedIds){this(order,edits,verifiedIds,List.of());}
        public Plan {verifiedIds=verifiedIds==null?Set.of():Set.copyOf(verifiedIds);warnings=warnings==null?List.of():List.copyOf(warnings);}
    }
    public record Applied(String text,List<String> notes) {}
    private static final Set<String> UNINFLECTED=Set.of("kubernetes","redis","aws","cypress","analysis","status","news","series","species","bonus","focus");
    private static final Map<String,String> ACTIONS=Map.ofEntries(Map.entry("testing","Tested"),Map.entry("designing","Designed"),Map.entry("implementing","Implemented"),Map.entry("maintaining","Maintained"),Map.entry("analyzing","Analyzed"),Map.entry("supporting","Supported"),Map.entry("creating","Developed"),Map.entry("building","Built"));
    public static Set<String> concepts(String text) {
        return words(ResumeTerminology.canonical(text),true);
    }
    static Set<String> literalConcepts(String text) {return words(text,false);}
    private static Set<String> words(String text,boolean aliases) {
        Set<String> result=new LinkedHashSet<>();
        Matcher m=Pattern.compile("[\\p{L}\\p{N}]+(?:\\.[\\p{L}\\p{N}]+)*(?:[+#]+)?").matcher(text.toLowerCase(Locale.ROOT));
        while(m.find()){String word=m.group();if(word.equals("utilizing"))word="using";if(STOP.contains(word)||word.length()<2)continue;String v=aliases?ALIASES.getOrDefault(word,word):word;if((!aliases||!ALIASES.containsKey(word))&&!UNINFLECTED.contains(v)&&v.matches("[a-z]+")&&v.endsWith("s")&&!v.endsWith("ss")&&v.length()>3)v=v.substring(0,v.length()-1);result.add(v);}
        return result;
    }
    static boolean editable(String line) {
        return ResumeEvidenceOrder.isBullet(line) || line.stripLeading().matches("(?i)(?:I\\s+)?(?:(?:was|am)\\s+)?(created|creating|developed|developing|built|implemented|managed|worked|helped|utilized|utilizing|used|responsible|collaborated|assisted|supported|improved|designed|maintained|prepared|tested|wrote|integrated|automated|deployed|debugged|configured|optimized|documented|analyzed|analysed)\\b.{15,}");
    }
    static boolean heading(String line){return line.strip().matches("(?i)(summary|profile|(?:work |professional )?experience|education|(?:personal |academic )?projects|(?:technical )?skills|certifications|achievements|languages)\\s*:?");}
    static List<ResumeEvidenceOrder.Bullet> units(String text) {
        List<ResumeEvidenceOrder.Bullet> units=new ArrayList<>();String[] lines=text.split("\\R",-1);
        boolean continuation=false;
        for(int i=0;i<lines.length;i++){
            String line=lines[i].strip();
            boolean statement=editable(lines[i]);
            // A capitalized tool after an unfinished preposition is also a clear PDF continuation.
            boolean wrapped=continuation&&!line.contains("@")&&!heading(line)&&(line.matches("[\\p{Ll}].{12,}")
                ||i>0&&lines[i-1].strip().matches("(?is).*\\b(?:using|with|via|and|in|for)\\s*$")
                    &&line.matches("[\\p{Lu}][\\p{L}\\p{N}+#.,()/& -]{2,}"));
            if(statement||wrapped)units.add(new ResumeEvidenceOrder.Bullet(i,lines[i]));
            continuation=(statement||wrapped)&&!line.matches(".*[.!?:]$");
        }
        return units;
    }
    static Plan local(String original,String jd) {
        Set<String> required=ResumeReview.requirementConcepts(jd);required.removeAll(Set.of("develop","design","implement","test","use","support","manage","improve","write"));List<Edit> edits=new ArrayList<>();
        for(var unit:units(original)) {
            if(Collections.disjoint(required,concepts(unit.text())))continue;
            String proposed=concise(unit.text()).replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)I\\s+(?=[a-z])","$1")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)(?:(?:Was|Am)\\s+)?Responsible for developing\\b","$1Developed")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)(?:(?:Was|Am)\\s+)?Responsible for managing\\b","$1Managed")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Created\\b","$1Developed")
                .replaceAll("(?i)\\butilized\\b","used").replaceAll("(?i)\\butilizing\\b","using").replaceAll("(?i)\\bin order to\\b","to")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Was responsible for managing\\b","$1Managed")
                .replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Was responsible for developing\\b","$1Developed");
            proposed=ResumeTerminology.align(proposed,jd);
            for(var action:ACTIONS.entrySet())proposed=proposed.replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)(?:(?:Was|Am)\\s+)?Responsible for "+action.getKey()+"\\b","$1"+action.getValue());
            // Prefer the role's wording without changing the original action's meaning or tense.
            if(Pattern.compile("(?i)\\bdevelop(?:ed|ing|ment|s)?\\b").matcher(jd).find())
                proposed=proposed.replaceFirst("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Built\\b","$1Developed");
            if(!proposed.equals(unit.text())&&editable(unit.text())) {
                int start=prefix(proposed).length();
                if(start<proposed.length())proposed=proposed.substring(0,start)+Character.toUpperCase(proposed.charAt(start))+proposed.substring(start+1);
            }
            if(!proposed.equals(unit.text()))edits.add(new Edit(unit.id(),proposed,List.of(unit.id())));
        }
        return new Plan(ResumeEvidenceOrder.localOrder(original,jd),edits);
    }
    static Applied apply(String original,Plan plan,boolean allowReorder) {
        if(plan==null||plan.edits()==null||plan.order()==null)throw invalid();
        ResumeEvidenceOrder.apply(original,plan.order());
        String[] lines=original.split("\\R",-1), changed=lines.clone();Set<Integer> seen=new HashSet<>(),editableIds=new HashSet<>(units(original).stream().map(ResumeEvidenceOrder.Bullet::id).toList());List<String> notes=new ArrayList<>();
        for(Edit edit:plan.edits()) {
            if(edit==null||edit.id()<0||edit.id()>=lines.length||!seen.add(edit.id())||!editableIds.contains(edit.id())||edit.text()==null||edit.text().contains("\n")||edit.text().contains("\r"))throw invalid();
            String before=lines[edit.id()], after=edit.text();
            Set<String> supported=new HashSet<>(concepts(before));
            if(edit.evidenceIds()==null || !edit.evidenceIds().contains(edit.id()))throw invalid();
            for(Integer evidence:edit.evidenceIds()) {
                if(evidence==null || evidence<0 || evidence>=lines.length || !sameGroup(editableIds,edit.id(),evidence))throw invalid();
                supported.addAll(concepts(lines[evidence]));
            }
            Set<String> actual=concepts(after), originalFacts=concepts(concise(before).replaceAll("(?i)\\bin order to\\b","to"));
            originalFacts.remove("responsible");
            boolean lexical=actual.containsAll(originalFacts)&&supported.containsAll(actual);
            boolean safe=(lexical||plan.verifiedIds().contains(edit.id()))&&groundedShape(before,after,
                edit.evidenceIds().stream().map(id->lines[id]).collect(java.util.stream.Collectors.joining("\n")));
            if(!safe){notes.add("Kept line "+(edit.id()+1)+": proposed wording could not pass the supporting-evidence checks.");continue;}
            changed[edit.id()]=after;
        }
        String result=String.join("\n",changed);
        if(allowReorder && plan.order()!=null)result=ResumeEvidenceOrder.apply(result,plan.order());
        return new Applied(result,notes);
    }
    // Remove only recognized boilerplate; preserve words belonging to actual experience claims.
    private static String concise(String text){
        var project=Pattern.compile("(?i)^(\\s*(?:[-*•▪●]|\\d+[.)])?\\s*)Worked on a project (?:where|in which) I (?:used|utilized) (.+?) to (build|develop|implement|design|test) (.+)$").matcher(text);
        if(project.matches()){
            String action=switch(project.group(3).toLowerCase(Locale.ROOT)){case "build"->"Built";case "develop"->"Developed";case "implement"->"Implemented";case "design"->"Designed";default->"Tested";};
            return project.group(1)+action+" "+project.group(4).replaceFirst("[.]$","")+" using "+project.group(2)+".";
        }
        return text.replaceAll("(?i)\\bwith the help of\\b","using")
            .replaceAll("(?i)\\b(?:which|that) (?:is|are) used to\\b","to")
            .replaceAll("(?i)\\bfor the purpose of\\b","for");
    }
    static boolean groundedShape(String before,String after,String cited){return groundingIssue(before,after,cited)==null;}
    static String groundingIssue(String before,String after,String cited){
        if(after.isBlank()||after.length()>Math.max(before.length()*1.5+40,180))return "Keep a nonempty, concise statement.";
        if(!prefix(before).equals(prefix(after)))return "Retain the exact original bullet prefix.";
        // Typographic hyphens must not turn an equivalent phrase into a new qualification.
        before=before.replace('\u2011','-').replace('\u2010','-');after=after.replace('\u2011','-').replace('\u2010','-');cited=cited.replace('\u2011','-').replace('\u2010','-');
        if(!numbers(before).equals(numbers(after))||!metricAnchors(before).equals(metricAnchors(after)))return "Retain each quantified noun phrase and qualifier verbatim. Do not turn a client count into a concurrent-load, capacity or impact claim.";
        if(!negation(before).equals(negation(after)))return "Retain the original negations and limitations.";
        Set<String> source=concepts(cited),target=concepts(after),original=concepts(before);
        if(assisted(before)&&!assisted(after))return "Retain the candidate's assistance/contribution level.";
        boolean supportedThreadSafety=source.stream().anyMatch(Set.of("concurrenthashmap","concurrent","concurrency","multithreading")::contains)
            &&Pattern.compile("(?i)\\bsafe(?:ly)?\\b").matcher(cited).find()
            &&Pattern.compile("(?i)\\bthread[- ]safe\\b").matcher(after).find()
            &&!concepts(after.replaceAll("(?i)\\bthread[- ]safe\\b","")).contains("thread");
        for(String scope:List.of("led","lead","owned","architected","expert","senior","production","enterprise","scalable","secure","optimized","reduced","increased","thread","asynchronous","async","microservice","distributed","transactional")){
            if(scope.equals("thread")&&supportedThreadSafety)continue;
            if(original.contains(scope)&&!target.contains(scope)||target.contains(scope)&&!source.contains(scope))return "Do not add or drop an unsupported scope claim: "+scope+".";
        }
        var skills=new JobSkillNormalizer();
        Set<String> originalSkills=new HashSet<>(skills.normalize(List.of(),"",ResumeTerminology.canonical(before)));
        Set<String> citedSkills=new HashSet<>(skills.normalize(List.of(),"",ResumeTerminology.canonical(cited)));
        Set<String> changedSkills=new HashSet<>(skills.normalize(List.of(),"",ResumeTerminology.canonical(after)));
        if(!changedSkills.containsAll(originalSkills)||!citedSkills.containsAll(changedSkills)
            ||!containsIdentifiers(after,identifiers(before))||!containsIdentifiers(cited,identifiers(after)))
            return "Preserve the original tools/identifiers and cite the actual source line for any borrowed technical detail.";
        return null;
    }
    static String normalizeEdit(String before,String after){
        String body=after.replace('\u2011','-').replace('\u2010','-').replaceFirst("^\\h*","");
        body=body.replaceFirst("^(?:[-*•▪●]\\h*|\\d+[.)]\\h+)","");
        return prefix(before)+body.stripTrailing();
    }
    static boolean cosmetic(String before,String after){
        if(after.length()<before.length()*.85)return false;
        String a=before.substring(prefix(before).length()).replaceFirst("(?i)^I\\s+","").replaceFirst("^\\p{L}+\\s*","");
        String b=after.substring(prefix(after).length()).replaceFirst("(?i)^I\\s+","").replaceFirst("^\\p{L}+\\s*","");
        return concepts(a.replaceAll("(?i)\\bvia\\b","using")).equals(concepts(b.replaceAll("(?i)\\bvia\\b","using")));
    }
    private static boolean assisted(String text){return text.substring(prefix(text).length()).matches("(?is)(?:I\\s+)?(?:assist(?:ed|ing)?|help(?:ed|ing)?|support(?:ed|ing)?|contribut(?:ed|ing))\\b.*");}
    private static Set<String> identifiers(String text){
        Set<String> result=new HashSet<>();var matcher=Pattern.compile("\\b(?:[A-Z]{2,}[A-Za-z0-9]*|[A-Z][a-z]+(?:[A-Z][A-Za-z0-9]*)+)\\b").matcher(ResumeTerminology.canonical(text));
        while(matcher.find()){String id=matcher.group().toLowerCase(Locale.ROOT);if(!Set.of("api","apis").contains(id))result.add(id);}return result;
    }
    private static boolean containsIdentifiers(String text,Set<String> identifiers){
        text=ResumeTerminology.canonical(text);
        for(String id:identifiers)if(!Pattern.compile("(?i)(?<![\\p{L}\\p{N}])"+Pattern.quote(id)+"(?![\\p{L}\\p{N}])").matcher(text).find())return false;
        return true;
    }
    private static List<String> metricAnchors(String text){
        List<String> result=new ArrayList<>();var number=Pattern.compile("[-+−]?(?:\\p{Sc}\\h*)?[-+−]?\\d+(?:[.,]\\d+)*%?(?:\\h*\\p{Sc})?").matcher(text);
        Set<String> stop=Set.of("and","or","for","of","in","on","using","with","to","by","from","through","across","as","within","without","developed","developing","built","managed","tested","designed","implemented","prepared","used","supported","assisted");
        while(number.find()){
            String prefix=text.substring(0,number.start());var qualifier=Pattern.compile("(?i)(up to|at least|more than|less than|over|under|approximately|around|about|nearly|at most|greater than)\\h*$").matcher(prefix);
            StringBuilder anchor=new StringBuilder(qualifier.find()?qualifier.group().strip()+" ":"");anchor.append(number.group());
            var tail=Pattern.compile("\\G\\h+([\\p{L}]+(?:[-'][\\p{L}]+)*)").matcher(text);tail.region(number.end(),text.length());
            int words=0;while(words<3&&tail.find()){String word=tail.group(1);if(stop.contains(word.toLowerCase(Locale.ROOT)))break;anchor.append(' ').append(word);words++;}
            result.add(anchor.toString().toLowerCase(Locale.ROOT).replaceAll("\\h+"," "));
        }
        return result;
    }
    private static String prefix(String s){var m=Pattern.compile("^\\s*(?:[-*•▪●]|\\d+[.)])?\\s*").matcher(s);return m.find()?m.group():"";}
    private static boolean sameGroup(Set<Integer> editableIds,int a,int b){for(int i=Math.min(a,b);i<=Math.max(a,b);i++)if(!editableIds.contains(i))return false;return true;}
    static List<String> numbers(String s){List<String> r=new ArrayList<>();var m=Pattern.compile("[-+−]?(?:\\p{Sc}\\h*)?[-+−]?\\d+(?:[.,]\\d+)*%?(?:\\h*\\p{Sc})?").matcher(s);while(m.find())r.add(m.group().replaceAll("\\h+",""));return r;}
    private static List<String> negation(String s){List<String> r=new ArrayList<>();var m=Pattern.compile("(?i)\\b(no|not|never|without)\\b").matcher(s);while(m.find())r.add(m.group().toLowerCase(Locale.ROOT));return r;}
    private static org.springframework.web.server.ResponseStatusException invalid(){return new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY,"The AI edit structure was invalid. No draft was saved; retry or use local tailoring.");}
}
