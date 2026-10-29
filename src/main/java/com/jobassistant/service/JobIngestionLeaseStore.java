package com.jobassistant.service;

import com.jobassistant.dto.JobSourceRefreshSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;

/** Short ownership/fencing transactions; never hold a connection while fetching a provider. */
@Service
public class JobIngestionLeaseStore {
    public record Lease(String source,String token){}
    public static class Lost extends IllegalStateException {public Lost(){super("Ingestion ownership expired; no further inventory or closure writes are allowed.");}}
    private final JdbcTemplate db;
    public JobIngestionLeaseStore(JdbcTemplate db){this.db=db;}
    @Transactional
    public Optional<Lease> claim(String source,boolean dueOnly){
        db.update("INSERT INTO job_ingestion_leases(source) VALUES(?) ON CONFLICT(source) DO NOTHING",source);
        var rows=db.queryForList("SELECT source FROM job_ingestion_leases WHERE source=? AND (lease_until IS NULL OR lease_until<clock_timestamp()) AND (?=false OR next_run_at IS NULL OR next_run_at<=clock_timestamp()) FOR UPDATE SKIP LOCKED",String.class,source,dueOnly);
        if(rows.isEmpty())return Optional.empty();
        var lease=new Lease(source,UUID.randomUUID().toString());
        db.update("UPDATE job_ingestion_leases SET lease_token=?,lease_until=clock_timestamp()+INTERVAL '2 minutes',last_attempt_at=clock_timestamp(),state='RUNNING',fetched=0,added=0,updated=0,skipped=0 WHERE source=?",lease.token(),source);
        return Optional.of(lease);
    }
    @Transactional
    public boolean renew(Lease lease){return db.update("UPDATE job_ingestion_leases SET lease_until=clock_timestamp()+INTERVAL '2 minutes' WHERE source=? AND lease_token=? AND lease_until>clock_timestamp()",lease.source(),lease.token())==1;}
    @Transactional(propagation=Propagation.MANDATORY)
    public void fence(Lease lease){
        db.queryForList("SELECT source FROM job_ingestion_leases WHERE source=? FOR UPDATE",String.class,lease.source());
        if(db.queryForObject("SELECT count(*) FROM job_ingestion_leases WHERE source=? AND lease_token=? AND lease_until>clock_timestamp()",Integer.class,lease.source(),lease.token())!=1)throw new Lost();
        // Canonical URL deduplication crosses providers. Serialize only one bounded write batch, never HTTP.
        db.queryForList("SELECT id FROM job_ingestion_mutex WHERE id=1 FOR UPDATE",Integer.class);
        if(!renew(lease))throw new Lost();
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void progress(Lease lease,JobSourceRefreshSummary batch){db.update("UPDATE job_ingestion_leases SET fetched=fetched+?,added=added+?,updated=updated+?,skipped=skipped+? WHERE source=? AND lease_token=?",batch.fetched(),batch.added(),batch.updated(),batch.skipped(),lease.source(),lease.token());}
    @Transactional
    public boolean finish(Lease lease,String state,long elapsedMs,long intervalMs){
        return finish(lease,state,elapsedMs,intervalMs,()->{});
    }
    @Transactional
    public boolean finish(Lease lease,String state,long elapsedMs,long intervalMs,Runnable healthUpdate){
        boolean owned=db.update("UPDATE job_ingestion_leases SET lease_token=NULL,lease_until=NULL,last_finished_at=clock_timestamp(),elapsed_ms=?,state=?,next_run_at=clock_timestamp()+(? * INTERVAL '1 millisecond') WHERE source=? AND lease_token=? AND lease_until>clock_timestamp()",elapsedMs,state,intervalMs,lease.source(),lease.token())==1;
        if(owned)healthUpdate.run();return owned;
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> status(){return db.queryForList("SELECT source,state,last_attempt_at,last_finished_at,lease_until,next_run_at,elapsed_ms,fetched,added,updated,skipped FROM job_ingestion_leases ORDER BY source");}
}
