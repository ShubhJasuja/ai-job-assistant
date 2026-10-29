package com.jobassistant.service;

import com.jobassistant.entity.Job;
import java.util.List;

/**
 * Job-source abstraction for permitted real or manually-curated ingestion.
 * Implementations must handle rate limits, partial failures, and normalization.
 */
public interface JobSource {
    String getSourceName();
    List<Job> fetch();
    /** A bounded search snapshot can age out without claiming the employer closed it. Complete boards use zero. */
    default int maximumObservationAgeDays(){return 0;}

    default JobSourceFetchResult fetchResult() {
        return new JobSourceFetchResult(fetch(), true);
    }
    /** Publish each available board/page without waiting for the remaining inventory. */
    default JobSourceFetchResult fetchIncrementally(java.util.function.Consumer<List<Job>> sink){
        var result=fetchResult();sink.accept(result.jobs());return result;
    }
}
