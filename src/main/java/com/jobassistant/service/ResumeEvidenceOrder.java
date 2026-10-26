package com.jobassistant.service;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Only existing bullet lines may move, and only within their original contiguous group. */
final class ResumeEvidenceOrder {
    record Bullet(int id, String text) {}
    static List<Bullet> bullets(String original) {
        String[] lines=original.split("\\R",-1);
        List<Bullet> result=new ArrayList<>();
        for(int i=0;i<lines.length;i++) if(isBullet(lines[i])) result.add(new Bullet(i,lines[i]));
        return result;
    }
    static boolean isBullet(String line) { return line.stripLeading().matches("(?:[-*•▪●]|\\d+[.)])\\s+.+"); }
    static List<Integer> localOrder(String original,String description) {
        Set<String> words=new HashSet<>(Arrays.asList(description.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#]+")));
        words.removeIf(w->w.length()<3 || Set.of("the","and","with","for","you","our","are","will","your","this","that","from","have").contains(w));
        return bullets(original).stream().sorted(Comparator.comparingLong((Bullet b)->words.stream().filter(w->Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(w)+"(?![\\p{L}\\p{N}])",Pattern.CASE_INSENSITIVE).matcher(b.text()).find()).count()).reversed()).map(Bullet::id).toList();
    }
    static String apply(String original,List<Integer> order) {
        List<Integer> expected=bullets(original).stream().map(Bullet::id).toList();
        if(order==null || order.size()!=expected.size() || new HashSet<>(order).size()!=order.size() || !new HashSet<>(order).equals(new HashSet<>(expected)))
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"AI returned an invalid evidence order. No draft was saved. Retry or use local tailoring.");
        Map<Integer,Integer> ranks=new HashMap<>();
        for(int i=0;i<order.size();i++) ranks.put(order.get(i),i);
        String[] lines=original.split("\\R",-1), output=lines.clone();
        for(int i=0;i<lines.length;) {
            if(!isBullet(lines[i])) {i++;continue;}
            int end=i+1;while(end<lines.length && isBullet(lines[end])) end++;
            List<Integer> group=new ArrayList<>();for(int j=i;j<end;j++)group.add(j);
            group.sort(Comparator.comparingInt(ranks::get));
            for(int j=0;j<group.size();j++) output[i+j]=lines[group.get(j)];
            i=end;
        }
        return String.join("\n",output);
    }
}
