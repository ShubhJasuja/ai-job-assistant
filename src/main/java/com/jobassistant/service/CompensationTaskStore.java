package com.jobassistant.service;

import com.jobassistant.entity.Job;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

/** Short database transactions only; provider HTTP never holds a database lock. */
@Service
@ConditionalOnProperty(name="job-sources.compensation.enabled",havingValue="true",matchIfMissing=true)
public class CompensationTaskStore {
    public record Task(long jobId,String sourceJobId,LocalDateTime sourceUpdated,String fingerprint,String token,int attempts) {}
    private final JdbcTemplate db;
    @org.springframework.beans.factory.annotation.Value("${job-sources.compensation.daily-request-limit:500}")
    private int dailyRequestLimit=500;
    public CompensationTaskStore(JdbcTemplate db){this.db=db;}

    @Transactional
    public void enqueue(Job job){
        if(!"greenhouse".equals(job.getSource())||job.getId()==null||job.getSalaryDisplay()!=null)return;
        db.update("""
            INSERT INTO job_compensation_tasks(job_id,source_job_id,source_updated_at,source_fingerprint)
            SELECT id,source_job_id,source_updated_at,md5(coalesce(description,'')||coalesce(source_updated_at::text,'')||source_job_id)
            FROM jobs WHERE id=? AND source='greenhouse' AND salary_display IS NULL
            ON CONFLICT(job_id) DO UPDATE SET
            source_job_id=excluded.source_job_id,source_updated_at=excluded.source_updated_at,
            source_fingerprint=excluded.source_fingerprint,
            next_attempt_at=CURRENT_TIMESTAMP,checked_at=NULL,attempts=0,lease_token=NULL,lease_until=NULL,last_result=NULL
            WHERE job_compensation_tasks.source_fingerprint<>excluded.source_fingerprint
            """,job.getId());
    }

    @Transactional
    public Optional<Task> claim(){
        // The shared source row bounds request starts across processes and persists 429 cooldowns.
        int limit=Math.max(0,Math.min(5000,dailyRequestLimit));
        var slots=db.queryForList("SELECT source FROM job_compensation_limits WHERE source='greenhouse' AND next_request_at<=CURRENT_TIMESTAMP AND (request_day<CURRENT_DATE OR requests_used<?) FOR UPDATE SKIP LOCKED",String.class,limit);
        if(limit==0)return Optional.empty();
        if(slots.isEmpty())return Optional.empty();
        var rows=db.query("""
            SELECT q.job_id,q.source_job_id,q.source_updated_at,q.attempts,q.source_fingerprint FROM job_compensation_tasks q
            JOIN jobs j ON j.id=q.job_id
            WHERE q.next_attempt_at<=CURRENT_TIMESTAMP AND (q.lease_until IS NULL OR q.lease_until<CURRENT_TIMESTAMP)
              AND j.is_active=true AND j.source='greenhouse'
              AND (j.salary_display IS NULL OR j.compensation_checked_at IS NOT NULL)
              AND q.source_job_id=j.source_job_id AND q.source_updated_at IS NOT DISTINCT FROM j.source_updated_at
              AND q.source_fingerprint=md5(coalesce(j.description,'')||coalesce(j.source_updated_at::text,'')||j.source_job_id)
            ORDER BY CASE WHEN q.checked_at IS NULL AND j.country_code='IN' THEN 0 WHEN q.checked_at IS NULL THEN 1 ELSE 2 END,
              q.next_attempt_at,j.published_at DESC NULLS LAST,q.job_id
            LIMIT 1 FOR UPDATE OF q SKIP LOCKED
            """,(rs,n)->new Task(rs.getLong(1),rs.getString(2),rs.getTimestamp(3)==null?null:rs.getTimestamp(3).toLocalDateTime(),rs.getString(5),UUID.randomUUID().toString(),rs.getInt(4)+1));
        if(rows.isEmpty())return Optional.empty();
        Task task=rows.getFirst();
        db.update("UPDATE job_compensation_tasks SET lease_token=?,lease_until=CURRENT_TIMESTAMP+INTERVAL '2 minutes',attempts=attempts+1 WHERE job_id=?",task.token(),task.jobId());
        db.update("UPDATE job_compensation_limits SET next_request_at=CURRENT_TIMESTAMP+INTERVAL '2 seconds',requests_used=CASE WHEN request_day=CURRENT_DATE THEN requests_used+1 ELSE 1 END,request_day=CURRENT_DATE WHERE source='greenhouse'");
        return Optional.of(task);
    }

    @Transactional
    public void complete(Task task,GreenhousePayEnrichment.Detail result){
        // Inventory takes the job lock before its queue row; use the same order to avoid deadlocks.
        db.queryForList("SELECT id FROM jobs WHERE id=? FOR NO KEY UPDATE",Long.class,task.jobId());
        // Lock/verify lease before applying results: an intervening inventory update invalidates old work.
        var owned=db.queryForList("SELECT job_id FROM job_compensation_tasks WHERE job_id=? AND lease_token=? AND lease_until>clock_timestamp() FOR UPDATE",Long.class,task.jobId(),task.token());
        if(owned.isEmpty())return;
        if(result.observed())db.update("""
            UPDATE jobs SET salary_display=?,compensation_checked_at=CURRENT_TIMESTAMP,updated_at=CURRENT_TIMESTAMP
            WHERE id=? AND source='greenhouse' AND source_job_id=? AND is_active=true
              AND (salary_display IS NULL OR compensation_checked_at IS NOT NULL)
              AND source_updated_at IS NOT DISTINCT FROM CAST(? AS timestamp)
              AND md5(coalesce(description,'')||coalesce(source_updated_at::text,'')||source_job_id)=?
            """,result.pay(),task.jobId(),task.sourceJobId(),task.sourceUpdated(),task.fingerprint());
        long delay=result.observed()?86400:Math.min(21600,300L*(1L<<Math.min(6,task.attempts()-1)));
        if(result.retryAfter()!=null)delay=Math.max(delay,result.retryAfter().getSeconds());
        db.update("UPDATE job_compensation_tasks SET checked_at=CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE checked_at END,next_attempt_at=CURRENT_TIMESTAMP+(? * INTERVAL '1 second'),lease_token=NULL,lease_until=NULL,last_result=? WHERE job_id=? AND lease_token=?",result.observed(),delay,result.status(),task.jobId(),task.token());
        if(result.retryAfter()!=null)db.update("UPDATE job_compensation_limits SET next_request_at=GREATEST(next_request_at,CURRENT_TIMESTAMP+(? * INTERVAL '1 second')) WHERE source='greenhouse'",delay);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> status(){
        var result=new LinkedHashMap<String,Object>();result.put("enabled",true);
        result.put("dailyRequestLimit",Math.max(0,Math.min(5000,dailyRequestLimit)));
        result.putAll(db.queryForMap("SELECT requests_used AS \"requestsUsed\",request_day AS \"requestDay\",next_request_at AS \"nextRequestAt\" FROM job_compensation_limits WHERE source='greenhouse'"));
        result.putAll(db.queryForMap("""
            SELECT count(*) AS \"queued\",count(*) FILTER(WHERE q.checked_at IS NOT NULL) AS \"checked\",
              count(*) FILTER(WHERE q.lease_until>CURRENT_TIMESTAMP) AS \"inFlight\"
            FROM job_compensation_tasks q JOIN jobs j ON j.id=q.job_id WHERE j.is_active=true AND j.source='greenhouse'
              AND (j.salary_display IS NULL OR j.compensation_checked_at IS NOT NULL)
            """));
        return result;
    }
}
