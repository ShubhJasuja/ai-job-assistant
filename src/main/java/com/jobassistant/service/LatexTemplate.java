package com.jobassistant.service;

import java.util.*;
import java.util.regex.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Source-span editing: untouched bytes, preamble, macros and environments stay in the template. */
public final class LatexTemplate {
    record Region(int outerStart,int start,int end,int outerEnd,String text) {}
    private LatexTemplate() {}
    public static boolean looksLikeTex(String s){
        if (s == null || s.length() > 200000) return false;
        String visible = maskComments(s);
        return visible.contains("\\documentclass") && visible.contains("\\begin{document}");
    }
    private static List<Region> regions(String source) {
        String visible=maskComments(source);
        int body=visible.indexOf("\\begin{document}"), documentEnd=visible.lastIndexOf("\\end{document}");
        if(body<0||documentEnd<body)throw invalid("Upload a complete single-file LaTeX document.");
        List<Region> result=new ArrayList<>();Matcher m=Pattern.compile("\\\\resumeItem\\s*\\{|\\\\item(?![A-Za-z])(?:\\[[^\\]]*\\])?\\h*").matcher(visible);m.region(body,documentEnd);
        while(m.find()) {
            int start=m.end(),end,outerEnd;
            if(m.group().startsWith("\\resumeItem")){
                end=closing(visible,start-1);
                if (end >= documentEnd) throw invalid("Unbalanced braces in LaTeX content.");
                outerEnd=end+1;
            } else {
                end=start;
                while (end<documentEnd && source.charAt(end)!='\r' && source.charAt(end)!='\n'
                    && !(source.charAt(end)=='%' && visible.charAt(end)==' ') && !visible.startsWith("\\end{",end)) end++;
                while (end>start && Character.isWhitespace(source.charAt(end-1))) end--;
                outerEnd=end;
            }
            String text=plain(visible.substring(start,end)).replaceAll("\\s+"," ").trim();
            if(!text.isBlank())result.add(new Region(m.start(),start,end,outerEnd,text));
            m.region(Math.max(outerEnd,m.end()),documentEnd);
        }
        return result;
    }
    public static String extract(String source) {
        if(source.length()>200000)throw invalid("LaTeX source exceeds 200,000 characters.");
        List<Region> regions=regions(source);StringBuilder body=new StringBuilder(source);
        for(int i=regions.size()-1;i>=0;i--){var r=regions.get(i);body.replace(r.outerStart,r.outerEnd,"\nPATHWISEBULLET"+i+"END\n");}
        String visible=maskComments(body.toString());
        int from=visible.indexOf("\\begin{document}")+"\\begin{document}".length(),to=visible.lastIndexOf("\\end{document}");
        String text=plain(visible.substring(from,to));
        for(int i=0;i<regions.size();i++)text=text.replace("PATHWISEBULLET"+i+"END","- "+regions.get(i).text);
        return text.lines().map(String::trim).filter(l->!l.isBlank()).reduce((a,b)->a+"\n"+b).orElse("");
    }
    public static String apply(String source,String original,String proposed) {
        if(!extract(source).equals(original))throw invalid("The stored LaTeX source and original text do not match. Reimport the original source.");
        String[] before=original.split("\\R",-1),after=proposed.split("\\R",-1);
        if(before.length!=after.length)throw invalid("LaTeX versions must keep the original line structure. Edit bullet wording only.");
        List<Region> regions=regions(source);Map<Integer,String> replacements=new HashMap<>();Set<Integer> used=new HashSet<>();
        for(int line=0;line<before.length;line++) {
            int region=-1;for(int j=0;j<regions.size();j++)if(!used.contains(j)&&before[line].equals("- "+regions.get(j).text)){region=j;used.add(j);break;}
            if(before[line].equals(after[line]))continue;
            if(region<0||!after[line].startsWith("- "))throw invalid("Only recognized LaTeX bullet content is editable; headings, contact details and layout are preserved.");
            var r=regions.get(region);String replacement=after[line].substring(2);
            replacements.put(region,formatReplacement(source.substring(r.start,r.end),replacement));
        }
        StringBuilder result=new StringBuilder(source);
        for(int i=regions.size()-1;i>=0;i--)if(replacements.containsKey(i)){var r=regions.get(i);result.replace(r.start,r.end,replacements.get(i));}
        return result.toString();
    }
    private static String formatReplacement(String raw,String replacement) {
        if (!raw.equals(maskComments(raw))) throw invalid("This bullet contains inline LaTeX comments. Keep it unchanged to preserve its source.");
        String result=escape(replacement);Matcher m=Pattern.compile("\\\\([A-Za-z]+)\\s*\\{").matcher(raw);List<String[]> atoms=new ArrayList<>();StringBuilder uncovered=new StringBuilder();int consumed=0;
        while(m.find()) {
            String command=m.group(1);int start=m.end(),end=closing(raw,start-1),outerEnd=end+1;String visible=plain(raw.substring(start,end));String fragment;
            if(command.equals("href")){int second=raw.indexOf('{',outerEnd);if(second<0)throw invalid("Malformed hyperlink in LaTeX bullet.");outerEnd=closing(raw,second)+1;visible=plain(raw.substring(second+1,outerEnd-1));fragment=raw.substring(m.start(),outerEnd);}
            else if(Set.of("textbf","textit","emph","underline","texttt").contains(command))fragment=raw.substring(m.start(),outerEnd);
            else throw invalid("This bullet uses a custom inline macro. Keep it unchanged or expose a plain-text resumeItem region.");
            String sought=visible;
            if(!replacement.contains(sought)&&!command.equals("href")&&!sought.contains(" ")) {
                for(String word:replacement.split("[^\\p{L}\\p{N}]+"))if(!ResumeRevision.concepts(word).isEmpty()&&ResumeRevision.concepts(word).equals(ResumeRevision.concepts(sought))) {fragment=raw.substring(m.start(),start)+escape(word)+"}";sought=word;break;}
            }
            String needle=escape(sought);int location=result.indexOf(needle);
            if(needle.isBlank()||location<0||result.indexOf(needle,location+needle.length())>=0)throw invalid("Wording would change or ambiguously move formatted text or a hyperlink. Keep that phrase unchanged.");
            String placeholder="PATHWISEFORMAT"+atoms.size()+"END";result=result.substring(0,location)+placeholder+result.substring(location+needle.length());atoms.add(new String[]{placeholder,fragment});
            uncovered.append(raw,consumed,m.start());consumed=outerEnd;
            m.region(outerEnd,raw.length());
        }
        // Unrecognized non-argument commands cannot safely be reconstructed.
        uncovered.append(raw.substring(consumed));
        String residual=uncovered.toString().replaceAll("\\\\[%&_#$\\{\\}]","");
        if(residual.contains("\\"))throw invalid("This bullet contains unsupported inline LaTeX. Preserve it or use a plain-text bullet region.");
        for(var atom:atoms)result=result.replace(atom[0],atom[1]);return result;
    }
    public static String escape(String text) {
        StringBuilder b=new StringBuilder();for(char c:text.toCharArray())b.append(switch(c){case '\\'->"\\textbackslash{}";case '%'->"\\%";case '&'->"\\&";case '_'->"\\_";case '$'->"\\$";case '#'->"\\#";case '{'->"\\{";case '}'->"\\}";case '~'->"\\textasciitilde{}";case '^'->"\\textasciicircum{}";default->String.valueOf(c);});return b.toString();
    }
    private static int closing(String s,int open) {int depth=1;for(int i=open+1;i<s.length();i++){if(s.charAt(i)=='\\'){i++;continue;}if(s.charAt(i)=='{')depth++;if(s.charAt(i)=='}'&&--depth==0)return i;}throw invalid("Unbalanced braces in LaTeX content.");}
    private static String maskComments(String source) {
        var masked = new StringBuilder(source);
        for (int i = 0; i < source.length(); i++) {
            if (source.charAt(i) == '\\') {
                i++;
            } else if (source.charAt(i) == '%') {
                while (i < source.length() && source.charAt(i) != '\r' && source.charAt(i) != '\n') masked.setCharAt(i++, ' ');
            }
        }
        return masked.toString();
    }
    static String plain(String s) {
        s=maskComments(s);
        s=s.replaceAll("\\\\href\\{[^{}]*}\\{([^{}]*)}","$1").replaceAll("\\\\(?:begin|end)\\{[^{}]*}","\n")
            .replaceAll("\\\\(?:vspace|hspace|fontsize|setlength)\\*?(?:\\[[^\\]]*])?\\{[^{}]*}","")
            .replaceAll("\\\\(?:textbackslash)\\{\\}","/")
            .replaceAll("\\\\([%&_#$])","$1").replace("\\{","(").replace("\\}",")")
            .replaceAll("\\\\\\\\", "\n").replaceAll("\\\\[A-Za-z]+\\*?(?:\\[[^\\]]*])?", "")
            .replace("{","").replace("}","").replace('~',' ');
        return s.replaceAll("[\\t ]+"," ").replaceAll(" *\\n *","\n").trim();
    }
    private static ResponseStatusException invalid(String s){return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,s);}
}
