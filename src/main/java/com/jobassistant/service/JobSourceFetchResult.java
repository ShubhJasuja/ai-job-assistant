package com.jobassistant.service;

import com.jobassistant.entity.Job;

import java.util.List;

public record JobSourceFetchResult(List<Job> jobs, boolean complete, boolean configured, java.util.Set<String> completePartitions,int reconciliationWindowDays) {
    public JobSourceFetchResult {
        jobs = List.copyOf(jobs);
        completePartitions=java.util.Set.copyOf(completePartitions);
        if(reconciliationWindowDays<0||reconciliationWindowDays>365)throw new IllegalArgumentException("Invalid source observation window");
    }
    public JobSourceFetchResult(List<Job> jobs,boolean complete,boolean configured,java.util.Set<String> partitions){this(jobs,complete,configured,partitions,0);}
    public JobSourceFetchResult(List<Job> jobs, boolean complete, boolean configured) {this(jobs,complete,configured,java.util.Set.of());}

    public JobSourceFetchResult(List<Job> jobs, boolean complete) {
        this(jobs, complete, true);
    }
}
