package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.enums.RemoteStatus;
import org.springframework.stereotype.Component;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.*;
import java.util.stream.Collectors;

/** Conservative evidence score, not a probability of an offer. Unknown criteria earn no points. */
@Component
public class MatchingEngine {
    private ApplicationIdentityService applicationIdentity;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    public void configureApplicationIdentity(ApplicationIdentityService applicationIdentity){this.applicationIdentity=applicationIdentity;}
    private final MatchingProperties props;
    public MatchingEngine(MatchingProperties props) { this.props=props; }
    public List<String> confirmedResumeSkills(User user){return applicationIdentity==null||user.getId()==null?List.of():applicationIdentity.matchingSkills(user.getId());}
    public JobMatch compute(User user,CandidateProfile profile,Job job) {return compute(user,profile,job,confirmedResumeSkills(user));}
    public JobMatch compute(User user,CandidateProfile profile,Job job,List<String> resumeSkills) {
        Set<String> candidate=safe(profile.getSkills()).stream().map(Skill::getName).filter(Objects::nonNull).map(MatchingEngine::canonicalSkill).collect(Collectors.toSet());
        resumeSkills.stream().map(MatchingEngine::canonicalSkill).forEach(candidate::add);
        Map<String,String> requirements=new LinkedHashMap<>();
        safe(job.getJobSkills()).stream().map(JobSkill::getSkill_name).filter(s->s!=null&&!s.isBlank()).forEach(s->requirements.putIfAbsent(canonicalSkill(s),s));
        List<String> matched=new ArrayList<>(),missing=new ArrayList<>();
        requirements.forEach((key,value)->{if(candidate.contains(key))matched.add(value);else missing.add(value);});
        int score=requirements.isEmpty()?0:(int)Math.round(props.getWeightSkills()*matched.size()/(double)requirements.size());
        StringBuilder explanation=new StringBuilder("Evidence fit, not a hiring probability. Unknown information earns no points. ");
        if(!resumeSkills.isEmpty())explanation.append("Includes user-confirmed skills from your current default resume. ");
        explanation.append(requirements.isEmpty()?"Skills: not specified. ":"Skills: "+matched.size()+" of "+requirements.size()+" listed skills evidenced ("+score+"/"+props.getWeightSkills()+"). ");
        if(!missing.isEmpty())explanation.append(resumeSkills.isEmpty()?"Not evidenced in profile: ":"Not evidenced in profile or confirmed resume: ").append(String.join(", ",missing)).append(". ");
        String description=JobText.cleanHtml(job.getDescription());
        Integer minimum=minimumYears(description);
        Integer years=candidateYears(profile);
        if(minimum==null) explanation.append("Experience: no explicit requirement found. ");
        else if(years==null) explanation.append("Experience: add years of experience to your profile. ");
        else { int points=years>=minimum?props.getWeightExperience():0;score+=points;explanation.append("Experience: ").append(years).append(" years; listed minimum ").append(minimum).append(" ("+points+"/"+props.getWeightExperience()+"). "); }
        String location=profile.getPreferredLocations();
        if(location==null&&profile.getPreferences()!=null)location=profile.getPreferences().getLocation();
        int locationScore=JobLocations.matches(location,job.getLocation()+("IN".equals(job.getCountryCode())?", India":""))?props.getWeightLocation():0;
        score+=locationScore;explanation.append("Location: ").append(location==null||location.isBlank()?"preference not set":locationScore>0?"matches a preferred location":"no preferred-location match").append(" ("+locationScore+"/"+props.getWeightLocation()+"). ");
        String lower=description.toLowerCase(Locale.ROOT);
        boolean degreeRequired=Pattern.compile("(?:bachelor|master|ph\\.?d)[^.!\\n]{0,60}(?:required|degree)|(?:required|minimum)[^.!\\n]{0,60}(?:bachelor|master|ph\\.?d)").matcher(lower).find();
        if(!degreeRequired) explanation.append("Education: no clear degree requirement assessed. ");
        else {
            int required=lower.contains("phd")||lower.contains("ph.d")?3:lower.contains("master")?2:1;
            boolean qualifies=safe(profile.getEducations()).stream().map(Education::getDegree).filter(Objects::nonNull).anyMatch(d->degreeRank(d)>=required);
            if(qualifies) score+=props.getWeightEducation();
            explanation.append("Education: ").append(qualifies?"degree level evidenced":"degree level not evidenced; check equivalent-experience options").append(". ");
        }
        Boolean remote=profile.getRemotePreference();
        if(remote==null&&profile.getPreferences()!=null)remote=profile.getPreferences().getRemoteOk();
        if(remote==null||job.getRemoteStatus()==null) explanation.append("Work arrangement: unknown or no preference. ");
        else {boolean fits=remote?(job.getRemoteStatus()==RemoteStatus.REMOTE||job.getRemoteStatus()==RemoteStatus.HYBRID):job.getRemoteStatus()==RemoteStatus.ON_SITE; if(fits)score+=props.getWeightRemote();explanation.append("Work arrangement: ").append(fits?"compatible":"different from preference").append("; remote roles may still restrict country. ");}
        String roles=profile.getPreferredRoles();if(roles==null&&profile.getPreferences()!=null)roles=profile.getPreferences().getRole();
        Set<String> desired=roleTokens(roles),actual=roleTokens(job.getTitle());
        long overlap=desired.stream().filter(actual::contains).count();
        int rolePoints=desired.isEmpty()?0:(int)Math.round(props.getWeightRole()*overlap/(double)desired.size());score+=rolePoints;
        explanation.append("Role keywords: ").append(overlap).append(" of ").append(desired.size()).append(" ("+rolePoints+"/"+props.getWeightRole()+").");
        return JobMatch.builder().user(user).job(job).score(Math.max(0,Math.min(100,score))).explanation(explanation.toString()).matchedSkills(String.join(",",matched)).missingSkills(String.join(",",missing)).calculatedAt(LocalDateTime.now()).build();
    }
    static String canonicalSkill(String s) {
        return switch(s.trim().toLowerCase(Locale.ROOT)) {case "react.js","reactjs"->"react";case "nodejs","node js"->"node.js";case "postgres"->"postgresql";default->s.trim().toLowerCase(Locale.ROOT);};
    }
    static Integer minimumYears(String text) {
        Matcher m=Pattern.compile("(?i)(\\d{1,2})(?:\\s*[-–]\\s*\\d{1,2}|\\s*\\+)?\\s*(?:years|yrs)\\s+(?:of\\s+)?[^.\\n]{0,50}?experience").matcher(text);
        Integer minimum=null;while(m.find()){int value=Integer.parseInt(m.group(1));if(value<=40)minimum=minimum==null?value:Math.max(minimum,value);}return minimum;
    }
    static Integer candidateYears(CandidateProfile p) {
        if(p.getExperienceYears()!=null) return Math.max(0,p.getExperienceYears());
        var intervals=safe(p.getExperiences()).stream().filter(e->e.getStartDate()!=null).map(e->new LocalDate[]{e.getStartDate(),e.getEndDate()==null?LocalDate.now():e.getEndDate().isAfter(LocalDate.now())?LocalDate.now():e.getEndDate()}).filter(a->a[1].isAfter(a[0])).sorted(Comparator.comparing(a->a[0])).toList();
        if(intervals.isEmpty())return null;
        long days=0;LocalDate start=intervals.get(0)[0],end=intervals.get(0)[1];
        for(int i=1;i<intervals.size();i++){var a=intervals.get(i);if(!a[0].isAfter(end)){if(a[1].isAfter(end))end=a[1];}else{days+=ChronoUnit.DAYS.between(start,end);start=a[0];end=a[1];}}days+=ChronoUnit.DAYS.between(start,end);return (int)(days/365.2425);
    }
    private static int degreeRank(String degree){String d=degree.toLowerCase(Locale.ROOT);if(d.contains("phd")||d.contains("ph.d")||d.contains("doctor"))return 3;if(d.contains("master")||d.matches("m\\.?s\\.?|mtech|m\\.tech|mba"))return 2;if(d.contains("bachelor")||d.matches("b\\.?s\\.?|btech|b\\.tech|b\\.?e\\.?|bsc"))return 1;return 0;}
    private static Set<String> roleTokens(String text){if(text==null)return Set.of();return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9+#]+" )).filter(t->t.length()>1&&!Set.of("senior","junior","lead","the","and","of","in","a","ii","iii").contains(t)).map(t->t.equals("developer")?"engineer":t).collect(Collectors.toSet());}
    private static <T> List<T> safe(List<T> list){return list==null?List.of():list;}
}
