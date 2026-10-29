package com.jobassistant.service;

import com.jobassistant.dto.*;
import com.jobassistant.entity.Job;
import org.slf4j.*;
import org.springframework.stereotype.Service;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class JobRefreshService {
    private static final Logger logger=LoggerFactory.getLogger(JobRefreshService.class);
    private final List<JobSource> sources;
    private final JobSourceIngestionWriter writer;
    private final JobSourceHealthRegistry healthRegistry;
    private final AtomicBoolean refreshing=new AtomicBoolean();
    private JobSourceProperties properties=new JobSourceProperties();
    private JobIngestionLeaseStore leases;
    @org.springframework.beans.factory.annotation.Autowired public void configure(JobSourceProperties properties){this.properties=properties;}
    @org.springframework.beans.factory.annotation.Autowired public void configureLeases(JobIngestionLeaseStore leases){this.leases=leases;}
    public JobRefreshService(List<JobSource> sources,JobSourceIngestionWriter writer,JobSourceHealthRegistry healthRegistry){this.sources=sources;this.writer=writer;this.healthRegistry=healthRegistry;sources.forEach(source->healthRegistry.register(source.getSourceName()));}
    public JobRefreshSummary refresh(){return refresh(false);}
    public JobRefreshSummary refreshDue(){return refresh(true);}
    private JobRefreshSummary refresh(boolean dueOnly){
        if(!refreshing.compareAndSet(false,true))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"A job refresh is already running. Try again after it finishes.");
        try(var pool=Executors.newFixedThreadPool(2);var pulse=Executors.newSingleThreadScheduledExecutor()){
            var pending=new ArrayList<Future<JobSourceRefreshSummary>>();
            for(var source:sources)pending.add(pool.submit(()->refreshSource(source,dueOnly,pulse)));
            var summaries=new ArrayList<JobSourceRefreshSummary>();
            for(var result:pending){var summary=result.get();if(summary!=null)summaries.add(summary);}
            if(!dueOnly&&summaries.isEmpty()&&!sources.isEmpty())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"These sources are already being refreshed by another worker.");
            return new JobRefreshSummary(summaries.stream().mapToInt(JobSourceRefreshSummary::fetched).sum(),summaries.stream().mapToInt(JobSourceRefreshSummary::added).sum(),summaries.stream().mapToInt(JobSourceRefreshSummary::updated).sum(),summaries.stream().mapToInt(JobSourceRefreshSummary::skipped).sum(),summaries);
        }catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new IllegalStateException("Job refresh interrupted.",interrupted);}
        catch(ExecutionException failure){throw new IllegalStateException("Job refresh worker failed.",failure.getCause());}
        finally{refreshing.set(false);}
    }
    private JobSourceRefreshSummary refreshSource(JobSource source,boolean dueOnly,ScheduledExecutorService pulse){
        String name=source.getSourceName();
        if(leases==null&&dueOnly&&!healthRegistry.due(name,properties.intervalFor(name)))return null;
        var lease=leases==null?null:leases.claim(name,dueOnly).orElse(null);
        if(leases!=null&&lease==null)return null;
        long started=System.nanoTime();LocalDateTime cutoff=LocalDateTime.now();
        int[] counts=new int[4];AtomicBoolean owned=new AtomicBoolean(true),validInventory=new AtomicBoolean(true);
        ScheduledFuture<?> heartbeat=lease==null?null:pulse.scheduleAtFixedRate(()->{try{if(!leases.renew(lease))owned.set(false);}catch(RuntimeException unavailable){owned.set(false);}},30,30,TimeUnit.SECONDS);
        String state="DOWN",failure=null;boolean successful=false;
        try{
            if(source.maximumObservationAgeDays()>0)reconcile(lease,name,Set.of(),LocalDateTime.now().minusDays(source.maximumObservationAgeDays()),true);
            var result=source.fetchIncrementally(jobs->{
                if(jobs==null)throw new IllegalStateException("Null inventory batch");
                for(int offset=0;offset<jobs.size()||offset==0;offset+=200){
                    if(!owned.get())throw new JobIngestionLeaseStore.Lost();
                    var batch=new ArrayList<>(jobs.subList(offset,Math.min(jobs.size(),offset+200)));counts[0]+=batch.size();
                    var saved=lease==null?writer.persist(name,batch):writer.persistFenced(lease,batch);
                    counts[1]+=saved.added();counts[2]+=saved.updated();counts[3]+=saved.skipped();
                    if(!saved.successful())validInventory.set(false);
                    if(jobs.isEmpty())break;
                }
            });
            if(result==null)throw new IllegalStateException("Null source result");
            if(!result.configured()){state="DISABLED";successful=true;}
            else if(!owned.get())throw new JobIngestionLeaseStore.Lost();
            else if(!validInventory.get()){state="DEGRADED";failure="InvalidInventory";}
            else if(!result.complete()){
                reconcile(lease,name,result.completePartitions(),cutoff,false);state="DEGRADED";failure="IncompleteRefresh";
            }else{
                reconcile(lease,name,Set.of(),result.reconciliationWindowDays()>0?LocalDateTime.now().minusDays(result.reconciliationWindowDays()):cutoff,true);state="UP";successful=true;
            }
        }catch(RuntimeException exception){failure=failureType(exception);logger.warn("Job source {} stopped ({}); committed batches remain available",name,failure);}
        finally{if(heartbeat!=null)heartbeat.cancel(false);}
        long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
        String finalState=state,finalFailure=failure;
        if(leases==null)recordHealth(name,state,failure);
        else if(!leases.finish(lease,state,elapsed,(successful?properties.intervalFor(name):Math.min(properties.intervalFor(name),900000)),()->recordHealth(name,finalState,finalFailure)))successful=false;
        logger.info("Job source {} finished: state={}, elapsedMs={}, fetched={}, added={}, updated={}, skipped={}",name,state,elapsed,counts[0],counts[1],counts[2],counts[3]);
        return new JobSourceRefreshSummary(name,counts[0],counts[1],counts[2],counts[3],successful);
    }
    private void reconcile(JobIngestionLeaseStore.Lease lease,String source,Set<String> partitions,LocalDateTime cutoff,boolean all){
        if(lease!=null){writer.reconcileFenced(lease,partitions,cutoff,all);return;}
        if(all)writer.deactivateNotSeenSince(source,cutoff);else for(String partition:partitions)writer.deactivatePartitionNotSeenSince(source,partition,cutoff);
    }
    private void recordHealth(String name,String state,String failure){switch(state){case "UP"->healthRegistry.recordSuccess(name);case "DISABLED"->healthRegistry.recordDisabled(name);case "DEGRADED"->healthRegistry.recordIncomplete(name);default->healthRegistry.recordFailure(name,failure==null?"RefreshFailed":failure);}}
    private String failureType(RuntimeException exception){
        if(exception instanceof JoobleJobSource.SourceFailure safe)return safe.type();
        if(exception instanceof org.springframework.web.client.RestClientResponseException response)return "HTTP "+response.getStatusCode().value();
        return exception.getClass().getSimpleName();
    }
}
