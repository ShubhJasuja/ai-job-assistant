package com.jobassistant.service;

import com.jobassistant.enums.RemoteStatus;

import java.util.Locale;
import java.util.regex.Pattern;

public final class JobText {
    private static final Pattern INTERNSHIP = Pattern.compile("\\b(?:intern|interns|internship|internships)\\b");
    private static final Pattern CONTRACT = Pattern.compile("\\bcontract\\b");

    private JobText() {}
    static String experienceLevel(String title){String value=java.util.Objects.toString(title,"").toLowerCase(Locale.ROOT);if(Pattern.compile("\\b(intern|internship|fresher|freshers|junior|entry[ -]level|graduate trainee)\\b").matcher(value).find())return "ENTRY_LEVEL";if(Pattern.compile("\\b(senior|staff|principal|lead|director|head|chief)\\b").matcher(value).find())return "SENIOR";if(Pattern.compile("\\bmid[ -]level\\b").matcher(value).find())return "MID_LEVEL";return null;}
    static void normalizeMetadata(com.jobassistant.entity.Job job){if(job.getCountryCode()==null)job.setCountryCode(JobLocations.countryOf(null,job.getLocation()));if(job.getExperienceLevel()==null)job.setExperienceLevel(experienceLevel(job.getTitle()));if(INTERNSHIP.matcher(java.util.Objects.toString(job.getTitle(),"").toLowerCase(Locale.ROOT)).find())job.setEmploymentType("INTERNSHIP");}

    public static String cleanHtml(String text) {
        if (text == null || text.isBlank()) return "";
        String decoded = text;
        for (int i=0;i<3;i++) {
            String next=org.jsoup.parser.Parser.unescapeEntities(decoded,false);
            if(next.equals(decoded)) break;
            decoded=next;
        }
        var document=org.jsoup.Jsoup.parse(decoded);
        document.select("script,style,noscript,iframe,svg").remove();
        document.select("p,div,li,br,h1,h2,h3,h4,tr").forEach(element -> element.appendText("\n"));
        return document.body().wholeText().replace('\u00a0',' ').replaceAll("[\\t\\x0B\\f\\r ]+"," ")
            .replaceAll(" *\\n *","\n").replaceAll("\\n{3,}","\n\n").trim();
    }

    static RemoteStatus remoteStatus(String text) {
        String normalized = text.toLowerCase(Locale.ROOT);
        if (normalized.contains("hybrid")) return RemoteStatus.HYBRID;
        if (normalized.contains("remote") || normalized.contains("work from home")) return RemoteStatus.REMOTE;
        if (normalized.contains("on-site") || normalized.contains("onsite")) return RemoteStatus.ON_SITE;
        return null;
    }

    static String employmentType(String title, String description) {
        String normalized = (title + " " + description).toLowerCase(Locale.ROOT);
        if (INTERNSHIP.matcher(normalized).find()) return "INTERNSHIP";
        if (CONTRACT.matcher(normalized).find()) return "CONTRACT";
        if (normalized.contains("part-time") || normalized.contains("part time")) return "PART_TIME";
        if (normalized.contains("full-time") || normalized.contains("full time")) return "FULL_TIME";
        return null;
    }
}
