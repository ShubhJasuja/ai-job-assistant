package com.jobassistant.service.assistance;

import java.util.*;

/** Observed browser state, never a claim that an external application was submitted. */
public record FormPreparation(String status,String message,List<Field> fields,List<String> missing,
                              String schemaHash,String destination,int steps) {
    public record Choice(String value,String label) {}
    public record Field(int step,String name,String label,String type,boolean required,String value,
                        List<Choice> choices,boolean filled,String answerKey) {}
    public boolean ready(){return "READY_FOR_REVIEW".equals(status)&&missing.isEmpty();}
    public static FormPreparation stopped(String message){return new FormPreparation("USER_ACTION_REQUIRED",message,List.of(),List.of(message),null,null,0);}
}
