package com.jobassistant.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;

/** Formats disclosed values without currency conversion, annualisation or inferred pay periods. */
public final class JobCompensation {
    private JobCompensation() {}
    /** Exact employer wording only: no synthesized amount, period, geography or salary classification. */
    public static String description(String description){
        if(description==null)return null;
        var label=java.util.regex.Pattern.compile("(?i)\\b(?:salary|stipend|base pay|pay range|compensation|ctc)\\b");
        var money=java.util.regex.Pattern.compile("(?i)(?:[$€£₹]\\s*\\d|\\b(?:INR|USD|EUR|GBP|CAD|AUD|SGD)\\s*\\d|\\d[\\d,.]*\\s*(?:INR|USD|EUR|GBP|CAD|AUD|SGD)\\b|\\b(?:Rs\\.?|rupees)\\s*\\d|\\b\\d[\\d,.]*(?:\\s*[-–]\\s*\\d[\\d,.]*)?\\s*(?:LPA\\b|lakhs?\\s+per\\s+annum\\b))");
        String[] lines=description.split("\\n");List<String> blocks=new ArrayList<>();List<String> qualifiers=new ArrayList<>();
        for(int i=0;i<lines.length;i++){
            String line=lines[i].trim();int next=i+1;while(next<lines.length&&lines[next].isBlank())next++;
            if(label.matcher(line).find()&&!money.matcher(line).find()&&(line.endsWith(":")||line.matches("(?i).*listed below\\.?"))&&next<lines.length&&money.matcher(lines[next]).find()){
                int previous=i-1;while(previous>=0&&lines[previous].isBlank())previous--;
                if(previous>=0&&lines[previous].matches("(?is).*\\b(?:only applicable|only applies|applicable to|for candidates based|for roles based|for positions based)\\b.*")&&!money.matcher(lines[previous]).find())qualifiers.add(lines[previous].trim());
                line+=" "+lines[next].trim();i=next;
            }
            blocks.add(line);
        }
        List<String> disclosed=new ArrayList<>();
        for(String sentence:String.join("\n",blocks).split("(?:\\n+|(?<=[.!?])\\s+(?=[A-Z]))")){
            String text=sentence.trim();
            if(text.length()>800||text.matches("(?is).*\\b(?:scam|fraud|salary expectations|salary history|previous salary|application fee)\\b.*"))continue;
            if(text.matches("(?is).*\\b(?:allowance|reimbursement|equipment budget|bonus)\\b.*")&&!text.matches("(?is).*\\b(?:salary|stipend|base pay|pay range|ctc)\\b.*"))continue;
            if(label.matcher(text).find()&&money.matcher(text).find()){
                if(disclosed.stream().mapToInt(String::length).sum()+text.length()+3>1000)return null; // Avoid presenting a partial multi-zone range.
                disclosed.add(text);
            }
        }
        if(!disclosed.isEmpty())for(String line:lines){
            String note=line.trim();
            if((qualifiers.contains(note)||note.matches("(?is).*\\b(?:OTE|on.target earnings|sales commissions|sales bonuses)\\b.*"))&&!money.matcher(note).find()){
                if(disclosed.stream().mapToInt(String::length).sum()+note.length()+18>1000)return null;
                disclosed.add("Employer note: "+note);
            }
        }
        return disclosed.isEmpty()?null:String.join(" ",disclosed);
    }
    public static String lever(JsonNode posting) {
        JsonNode range=posting.path("salaryRange");
        String formatted=range(range.path("min"),range.path("max"),range.path("currency").asText(),range.path("interval").asText(),false);
        return formatted!=null?formatted:raw(posting.path("salaryDescription").asText(null));
    }
    public static String ashby(JsonNode posting) {
        JsonNode pay=posting.path("compensation");
        String summary=raw(pay.path("compensationTierSummary").asText(null));
        if(summary!=null)return summary; // Retains zone, equity, bonus and employer-estimate qualifications.
        List<String> values=new ArrayList<>();
        for(JsonNode component:pay.path("summaryComponents")) {
            if(!"Salary".equals(component.path("compensationType").asText()))continue;
            String value=range(component.path("minValue"),component.path("maxValue"),component.path("currencyCode").asText(),component.path("interval").asText(),false);
            if(value!=null)values.add(value);
        }
        return values.isEmpty()?raw(pay.path("scrapeableCompensationSalarySummary").asText(null)):raw(String.join("; ",values));
    }
    public static String greenhouse(JsonNode posting) {
        List<String> values=new ArrayList<>();
        for(JsonNode pay:posting.path("pay_input_ranges")) {
            String amount=range(pay.path("min_cents"),pay.path("max_cents"),pay.path("currency_type").asText(),"",true);
            if(amount!=null){String title=raw(pay.path("title").asText(null));values.add((title==null?"":title+": ")+amount);}
        }
        return values.isEmpty()?null:raw(String.join("; ",values));
    }
    static String range(JsonNode min,JsonNode max,String currency,String period,boolean cents) {
        BigDecimal low=amount(min,cents),high=amount(max,cents);
        if((!min.isMissingNode()&&!min.isNull()&&low==null)||(!max.isMissingNode()&&!max.isNull()&&high==null))return null;
        if(low==null&&high==null||!currency.matches("[A-Z]{3}")||low!=null&&high!=null&&low.compareTo(high)>0)return null;
        // Some ATS feeds use all-zero ranges as placeholders. They do not establish a paid or unpaid offer.
        if((low==null||low.signum()==0)&&(high==null||high.signum()==0))return null;
        try{Currency.getInstance(currency);}catch(RuntimeException invalid){return null;}
        String symbol=currency.equals("INR")?"₹":currency+" ";
        String value=low==null?"Up to "+symbol+number(high,currency):high==null?"From "+symbol+number(low,currency):low.compareTo(high)==0?symbol+number(low,currency):symbol+number(low,currency)+"–"+symbol+number(high,currency);
        String unit=switch(period.toLowerCase(Locale.ROOT)){case "per-year","year","yearly","1 year"->"/year";case "per-month","month","monthly","1 month"->"/month";case "per-hour","hour","hourly","1 hour"->"/hour";case "per-week","week","weekly","1 week"->"/week";case "per-day","day","daily","1 day"->"/day";default->period.isBlank()?" (period not specified)":" ("+JobText.cleanHtml(period)+")";};
        return value+unit;
    }
    private static BigDecimal amount(JsonNode node,boolean cents) {
        if(!node.isNumber())return null;
        try{
            BigDecimal number=node.decimalValue();
            if(number.signum()<0||number.precision()>18||number.precision()-number.scale()>15||Math.abs((long)number.scale())>8)return null;
            return cents?number.movePointLeft(2):number;
        }catch(RuntimeException invalid){return null;}
    }
    private static String number(BigDecimal value,String currency) {
        if(currency.equals("INR")){
            String[] parts=value.stripTrailingZeros().toPlainString().split("\\.");String digits=parts[0];
            if(digits.length()>3){String end=digits.substring(digits.length()-3),prefix=digits.substring(0,digits.length()-3);digits=prefix.replaceAll("(\\d)(?=(\\d{2})+$)","$1,")+","+end;}
            return digits+(parts.length>1?"."+parts[1]:"");
        }
        NumberFormat format=NumberFormat.getNumberInstance(Locale.US);format.setMaximumFractionDigits(4);return format.format(value);
    }
    public static String raw(String value){if(value==null)return null;String clean=JobText.cleanHtml(value).trim();return clean.isBlank()?null:clean.substring(0,Math.min(1000,clean.length()));}
}
