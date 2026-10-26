package com.jobassistant.service;
import java.net.URI;
import java.util.*;
/** Only ATS URLs with an explicit stable posting id are strong enough to merge. */
public final class CanonicalPostingKey {
    private CanonicalPostingKey(){}
    public static String of(String value){
        if(value==null||value.isBlank())return null;
        try{
            URI uri=URI.create(value);if(!"https".equals(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getPort()!=-1&&uri.getPort()!=443)return null;
            String host=uri.getHost().toLowerCase(Locale.ROOT),path=uri.getPath();
            if(List.of("boards.greenhouse.io","job-boards.greenhouse.io").contains(host)&&path.matches("/[A-Za-z0-9_-]+/jobs/[0-9]+/?"))return "greenhouse:"+path.replaceAll("/$","").toLowerCase(Locale.ROOT);
            if(List.of("boards.eu.greenhouse.io","job-boards.eu.greenhouse.io").contains(host)&&path.matches("/[A-Za-z0-9_-]+/jobs/[0-9]+/?"))return "greenhouse-eu:"+path.replaceAll("/$","").toLowerCase(Locale.ROOT);
            if(List.of("jobs.lever.co","jobs.ashbyhq.com").contains(host)&&path.matches("/[A-Za-z0-9_-]+/[0-9a-fA-F-]{36}(/application|/apply)?/?"))return host+":"+path.replaceAll("/(application|apply)/?$","").replaceAll("/$","").toLowerCase(Locale.ROOT);
        }catch(RuntimeException ignored){}
        return null;
    }
}
