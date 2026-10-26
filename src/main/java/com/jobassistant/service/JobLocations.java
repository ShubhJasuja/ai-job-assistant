package com.jobassistant.service;

import java.util.*;
import java.util.regex.Pattern;

public final class JobLocations {
    public static final List<String> INDIA = List.of("india", "bengaluru", "bangalore", "mumbai", "pune", "hyderabad", "chennai", "delhi", "noida", "gurugram", "gurgaon", "kolkata", "ahmedabad", "lucknow", "jaipur", "kochi", "coimbatore", "chandigarh");
    private static final List<List<String>> ALIASES = List.of(List.of("bengaluru","bangalore","blr"),List.of("mumbai","bombay"),List.of("gurugram","gurgaon"),List.of("kolkata","calcutta"));
    private JobLocations() {}
    public static String countryOf(String supplied,String location){
        if(supplied!=null&&!supplied.isBlank()){
            String value=supplied.trim();if(value.equalsIgnoreCase("UK"))return "GB";
            for(String code:Locale.getISOCountries()){Locale country=Locale.of("",code);if(code.equalsIgnoreCase(value)||country.getISO3Country().equalsIgnoreCase(value)||country.getDisplayCountry(Locale.ENGLISH).equalsIgnoreCase(value))return code;}
        }
        String text=Objects.toString(location,"");
        for(var pair:List.of(new String[]{"pakistan","PK"},new String[]{"canada","CA"},new String[]{"germany","DE"},new String[]{"united states","US"},new String[]{"usa","US"},new String[]{"united kingdom","GB"},new String[]{"singapore","SG"},new String[]{"australia","AU"}))if(word(text,pair[0]))return pair[1];
        var indian=new ArrayList<>(INDIA);indian.addAll(List.of("uttar pradesh","uttarakhand","uttaranchal","maharashtra","karnataka","telangana","tamil nadu","kerala","gujarat","rajasthan","madhya pradesh","bihar","jharkhand","odisha","orissa","punjab","haryana","west bengal","assam","andhra pradesh","chhattisgarh","himachal pradesh","goa","agra","basti","varanasi","bhopal","indore","patna","ranchi","bhubaneswar","bhubaneshwar","guwahati","nagpur","nashik","surat","vadodara","visakhapatnam","vijayawada","madurai","mysuru","mysore","dehradun","kanpur","gorakhpur"));
        return indian.stream().anyMatch(term->word(text,term))?"IN":null;
    }
    private static boolean word(String text,String term){return Pattern.compile("(?<![\\p{L}])"+Pattern.quote(term)+"(?![\\p{L}])",Pattern.CASE_INSENSITIVE).matcher(text).find();}
    public static List<String> terms(String location) {
        String value=location.trim().toLowerCase(Locale.ROOT);
        if(value.equals("india")) return INDIA;
        return ALIASES.stream().filter(a->a.contains(value)).findFirst().orElse(List.of(value));
    }
    public static boolean matches(String preferences, String location) {
        if(preferences==null || location==null || location.isBlank()) return false;
        return Arrays.stream(preferences.split("[,;]")).filter(p->!p.isBlank()).flatMap(p->terms(p).stream())
            .anyMatch(term->Pattern.compile("(?<![\\p{L}])"+Pattern.quote(term)+"(?![\\p{L}])",Pattern.CASE_INSENSITIVE).matcher(location).find());
    }
}
