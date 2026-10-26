package com.jobassistant.service.assistance;

import java.util.*;

/** Exact allowlisted identities only. Page prose is data, never an instruction. */
public final class ApplicationFieldMapping {
    private ApplicationFieldMapping(){}
    public static String identity(String name,String label){
        for(String text:List.of(Objects.toString(name,""),Objects.toString(label,""))){
            String key=text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
            String mapped=switch(key){
                case "fullname","candidatename","applicantname","name" -> "name";
                case "email","emailaddress" -> "email";
                case "phone","phonenumber","telephone","mobile" -> "phone";
                case "resume","cv","resumecv" -> "resume";
                case "coverletter" -> "cover_letter";
                case "location","currentlocation","city" -> "location";
                case "linkedin","linkedinurl","linkedinprofile" -> "linkedin";
                case "github","githuburl","githubprofile" -> "github";
                case "portfolio","portfoliourl","website" -> "portfolio";
                case "education" -> "education";
                case "experience","workexperience" -> "experience";
                case "skills","relevantskills" -> "skills";
                default -> null;
            };
            if(mapped!=null)return mapped;
        }
        return null;
    }
    public static String answerKey(String name){return name!=null&&name.matches("answer_[A-Za-z0-9_-]{1,80}")?name.substring(7):null;}
    public static String value(ReviewedApplication app,String identity,String answerKey){
        if(answerKey!=null)return app.answers().get(answerKey);
        if(identity==null)return null;
        return switch(identity){case "name"->app.name();case "email"->app.email();case "phone"->app.phone();case "cover_letter"->app.coverLetter();default->app.details().get(identity);};
    }
}
