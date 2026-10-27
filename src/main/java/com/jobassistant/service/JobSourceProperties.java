package com.jobassistant.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "job-sources")
public class JobSourceProperties {
    private List<String> greenhouseBoards = new ArrayList<>();
    private List<String> leverSites = new ArrayList<>();
    private List<String> rssFeeds = new ArrayList<>();
    private List<String> ashbyBoards = new ArrayList<>();
    private java.util.Map<String,Long> sourceIntervalsMs = new java.util.HashMap<>();
    private long refreshIntervalMs = 21_600_000;
    private boolean scheduleEnabled=true;
    private int greenhousePayRequestsPerRefresh=12;
    public int getGreenhousePayRequestsPerRefresh(){return greenhousePayRequestsPerRefresh;}
    public void setGreenhousePayRequestsPerRefresh(int value){greenhousePayRequestsPerRefresh=value;}
    public boolean isScheduleEnabled(){return scheduleEnabled;}
    public void setScheduleEnabled(boolean enabled){scheduleEnabled=enabled;}

    public List<String> getGreenhouseBoards() { return greenhouseBoards; }
    public void setGreenhouseBoards(List<String> greenhouseBoards) { this.greenhouseBoards = greenhouseBoards; }
    public List<String> getLeverSites() { return leverSites; }
    public void setLeverSites(List<String> leverSites) { this.leverSites = leverSites; }
    public List<String> getRssFeeds() { return rssFeeds; }
    public List<String> getAshbyBoards() { return ashbyBoards; }
    public void setAshbyBoards(List<String> boards) {ashbyBoards=boards;}
    public java.util.Map<String,Long> getSourceIntervalsMs(){return sourceIntervalsMs;}
    public void setSourceIntervalsMs(java.util.Map<String,Long> values){sourceIntervalsMs=values;}
    public long intervalFor(String source){return Math.max(60_000,sourceIntervalsMs.getOrDefault(source,refreshIntervalMs));}
    public void setRssFeeds(List<String> rssFeeds) { this.rssFeeds = rssFeeds; }
    public long getRefreshIntervalMs() { return refreshIntervalMs; }
    public void setRefreshIntervalMs(long refreshIntervalMs) { this.refreshIntervalMs = refreshIntervalMs; }
}
