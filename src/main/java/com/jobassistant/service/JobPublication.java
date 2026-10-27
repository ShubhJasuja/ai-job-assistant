package com.jobassistant.service;

import com.jobassistant.entity.Job;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Source timestamps require an explicit offset; date-only values retain their precision. */
public final class JobPublication {
    private JobPublication() {}
    public static Instant instant(String value) {
        if(value==null||value.isBlank())return null;
        try{return OffsetDateTime.parse(value).toInstant();}catch(RuntimeException ignored){}
        try{return ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();}catch(RuntimeException ignored){return null;}
    }
    public static void apply(Job job,String value) {
        Instant timestamp=instant(value);
        // Future publication is not evidence of a currently published vacancy.
        if(timestamp!=null&&timestamp.isAfter(Instant.now())){job.setPublishedAt(null);job.setPostedDate(null);job.setPublicationBasis("UNKNOWN");return;}
        job.setPublishedAt(timestamp);
        if(timestamp!=null){job.setPostedDate(timestamp.atOffset(ZoneOffset.UTC).toLocalDate());job.setPublicationBasis("PUBLISHED");return;}
        try{job.setPostedDate(LocalDate.parse(value));job.setPublicationBasis("DATE");}
        catch(RuntimeException ignored){job.setPostedDate(null);job.setPublicationBasis("UNKNOWN");}
    }
}
