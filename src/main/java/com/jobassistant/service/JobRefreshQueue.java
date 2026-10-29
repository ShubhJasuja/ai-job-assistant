package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.dto.JobRefreshSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
public class JobRefreshQueue {
    public record Request(String requestId,String state,Instant requestedAt,Instant startedAt,Instant completedAt,JobRefreshSummary summary,String error){}
    public record Claim(String requestId,String token,boolean dueOnly){}
    private final JdbcTemplate db;private final ObjectMapper json;
    public JobRefreshQueue(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
    @Transactional public Request request(Long owner){
        String state=db.queryForObject("SELECT state FROM job_refresh_request WHERE id=1 FOR UPDATE",String.class);
        if(!Set.of("PENDING","RUNNING","AUTO_PENDING","AUTO_RUNNING").contains(state))enqueue(owner,false);
        return status();
    }
    @Transactional public void scheduleDue(){String state=db.queryForObject("SELECT state FROM job_refresh_request WHERE id=1 FOR UPDATE",String.class);if(!Set.of("PENDING","RUNNING","AUTO_PENDING","AUTO_RUNNING").contains(state))enqueue(null,true);}
    private void enqueue(Long owner,boolean automatic){db.update("UPDATE job_refresh_request SET request_id=?,requested_by=?,state=?,requested_at=clock_timestamp(),started_at=NULL,completed_at=NULL,lease_token=NULL,lease_until=NULL,summary_json=NULL,error_code=NULL WHERE id=1",UUID.randomUUID().toString(),owner,automatic?"AUTO_PENDING":"PENDING");}
    @Transactional public Optional<Claim> claim(){
        var available=db.query("SELECT request_id,state FROM job_refresh_request WHERE id=1 AND (state IN ('PENDING','AUTO_PENDING') OR (state IN ('RUNNING','AUTO_RUNNING') AND lease_until<clock_timestamp())) FOR UPDATE SKIP LOCKED",(row,index)->new Claim(row.getString(1),UUID.randomUUID().toString(),row.getString(2).startsWith("AUTO_")));
        if(available.isEmpty())return Optional.empty();var claim=available.getFirst();
        db.update("UPDATE job_refresh_request SET state=?,started_at=COALESCE(started_at,clock_timestamp()),lease_token=?,lease_until=clock_timestamp()+INTERVAL '2 minutes' WHERE id=1",claim.dueOnly()?"AUTO_RUNNING":"RUNNING",claim.token());return Optional.of(claim);
    }
    @Transactional public boolean renew(Claim claim){return db.update("UPDATE job_refresh_request SET lease_until=clock_timestamp()+INTERVAL '2 minutes' WHERE id=1 AND request_id=? AND lease_token=? AND lease_until>clock_timestamp()",claim.requestId(),claim.token())==1;}
    @Transactional public void finish(Claim claim,JobRefreshSummary summary,boolean retry){
        String encoded=null;if(summary!=null)try{encoded=json.writeValueAsString(summary);}catch(Exception failure){throw new IllegalStateException("Cannot encode catalog refresh summary.");}
        db.update("UPDATE job_refresh_request SET state=?,completed_at=CASE WHEN ? THEN NULL ELSE clock_timestamp() END,lease_token=NULL,lease_until=NULL,summary_json=?,error_code=? WHERE id=1 AND request_id=? AND lease_token=? AND lease_until>clock_timestamp()",retry?(claim.dueOnly()?"AUTO_PENDING":"PENDING"):summary==null?"FAILED":"SUCCEEDED",retry,encoded,retry||summary!=null?null:"REFRESH_INTERRUPTED",claim.requestId(),claim.token());
    }
    @Transactional(readOnly=true) public Request status(){return db.queryForObject("SELECT request_id,state,requested_at,started_at,completed_at,summary_json,error_code FROM job_refresh_request WHERE id=1",(row,index)->{
        JobRefreshSummary summary=null;try{if(row.getString(6)!=null)summary=json.readValue(row.getString(6),JobRefreshSummary.class);}catch(Exception invalid){throw new IllegalStateException("Cannot read catalog refresh summary.");}
        return new Request(row.getString(1),row.getString(2).replace("AUTO_",""),instant(row.getTimestamp(3)),instant(row.getTimestamp(4)),instant(row.getTimestamp(5)),summary,row.getString(7));
    });}
    private static Instant instant(java.sql.Timestamp value){return value==null?null:value.toInstant();}
}
