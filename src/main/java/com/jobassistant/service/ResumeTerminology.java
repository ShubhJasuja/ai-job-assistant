package com.jobassistant.service;

import java.util.*;
import java.util.regex.Pattern;

/** Equivalent spellings only. A job requirement never supplies new candidate evidence. */
final class ResumeTerminology {
    private ResumeTerminology() {}
    private static final List<List<String>> GROUPS=List.of(
        List.of("Spring Boot","SpringBoot"), List.of("PostgreSQL","Postgres"),
        List.of("Node.js","NodeJS","Node JS"), List.of("React","React.js","ReactJS"),
        List.of("JavaScript","Java Script"), List.of("TypeScript","Type Script"),
        List.of("REST","RESTful"), List.of("object oriented programming","object-oriented programming","OOP"),
        List.of("data structures and algorithms","DSA"), List.of("quality assurance","QA")
    );
    private static Pattern term(String text){return Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(text)+"(?![\\p{L}\\p{N}])",Pattern.CASE_INSENSITIVE);}
    private static Pattern groupPattern(List<String> group){return Pattern.compile("(?<![\\p{L}\\p{N}])(?:"+group.stream().sorted(Comparator.comparingInt(String::length).reversed()).map(Pattern::quote).collect(java.util.stream.Collectors.joining("|"))+")(?![\\p{L}\\p{N}])",Pattern.CASE_INSENSITIVE);}
    static String canonical(String text){
        for(var group:GROUPS)text=groupPattern(group).matcher(text).replaceAll(java.util.regex.Matcher.quoteReplacement(group.getFirst()));
        return text;
    }
    static String align(String text,String description){
        for(var group:GROUPS){
            String target=group.stream().filter(value->term(value).matcher(description).find()).max(Comparator.comparingInt(String::length)).orElse(null);
            if(target==null)continue;
            text=groupPattern(group).matcher(text).replaceAll(java.util.regex.Matcher.quoteReplacement(target));
        }
        return text;
    }
}
