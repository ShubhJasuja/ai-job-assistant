package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.repository.UserRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.zip.*;

/** Account-owned content only. Shared jobs and other candidates are never deleted. */
@Service
public class AccountDataService {
    private final JdbcTemplate db;
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final ObjectMapper json;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    public AccountDataService(JdbcTemplate db,UserRepository users,PasswordEncoder passwords,ObjectMapper json){this.db=db;this.users=users;this.passwords=passwords;this.json=json;}

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public void export(Long owner,OutputStream output)throws IOException{
        try(var zip=new ZipOutputStream(output,StandardCharsets.UTF_8)){
            zip.putNextEntry(new ZipEntry("manifest.json"));zip.write(json.writeValueAsBytes(Map.of("product","Pathwise","formatVersion",1,"createdAt",Instant.now().toString(),"contentFormat","One JSON object per line in each .ndjson file","securityCredentialsIncluded",false)));zip.closeEntry();
            table(zip,"account","select id,email,name,role,created_at,updated_at,email_verified_at from users where id=?",owner);
            table(zip,"profile","select * from candidate_profiles where user_id=?",owner);
            for(String table:List.of("educations","experiences","projects","skills","preferences"))table(zip,table,"select * from "+table+" where profile_id in (select id from candidate_profiles where user_id=?)",owner);
            for(String table:List.of("resumes","workspace_items","applications","application_drafts","job_user_states","job_matches","cover_letters","interview_preparation","application_identities","notification_preferences","notification_search_cursors","notification_deliveries","browser_autofill_exports","product_insight_preferences","product_usage_events","product_feedback"))table(zip,table,"select * from "+table+" where user_id=?",owner);
            table(zip,"application_events","select * from application_events where application_id in (select id from applications where user_id=?)",owner);
            table(zip,"resume_original_pdfs","select * from resume_original_pdfs where resume_id in (select id from resumes where user_id=?)",owner);
            table(zip,"application_preparation_events","select * from application_preparation_events where draft_id in (select id from application_drafts where user_id=?)",owner);
            table(zip,"application_execution_tasks","select * from application_execution_tasks where draft_id in (select id from application_drafts where user_id=?)",owner);
            table(zip,"sessions","select id,created_at,expires_at,revoked_at from auth_sessions where user_id=?",owner);
            table(zip,"email_history","select id,subject,created_at,expires_at,sent_at,attempts,state from outbound_emails where user_id=?",owner);
        }
    }
    private void table(ZipOutputStream zip,String name,String sql,Long owner)throws IOException{
        zip.putNextEntry(new ZipEntry(name+".ndjson"));
        db.query(connection->{var statement=connection.prepareStatement(sql);statement.setLong(1,owner);statement.setFetchSize(100);return statement;},(org.springframework.jdbc.core.RowCallbackHandler)row->{
            var columns=row.getMetaData();Map<String,Object> item=new LinkedHashMap<>();
            for(int i=1;i<=columns.getColumnCount();i++){
                Object value=row.getObject(i);if(value instanceof java.sql.Clob clob)value=clob.getSubString(1,Math.toIntExact(clob.length()));
                if(value instanceof java.sql.Array array)value=array.getArray();
                if(value!=null&&columns.getColumnType(i)==java.sql.Types.OTHER)value=value.toString();
                item.put(columns.getColumnLabel(i).toLowerCase(Locale.ROOT),value);
            }
            try{zip.write(json.writeValueAsBytes(item));zip.write('\n');}catch(IOException unavailable){throw new UncheckedIOException(unavailable);}
        });zip.closeEntry();
    }
    @Transactional
    public void delete(Long ownerId,String password,String confirmation){
        if(!"DELETE MY ACCOUNT".equals(confirmation))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Type DELETE MY ACCOUNT to confirm.");
        var owner=users.findForApplicationCreation(ownerId).orElseThrow();em.refresh(owner);
        if(password==null||password.getBytes(StandardCharsets.UTF_8).length>72||!passwords.matches(password,owner.getPasswordHash()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Current password is incorrect.");
        // Lock the same drafts as execution before inspecting their current state.
        db.queryForList("select id from application_drafts where user_id=? order by id for update",ownerId);
        Integer active=db.queryForObject("select count(*) from application_drafts where user_id=? and status in ('SUBMITTING','UNCERTAIN')",Integer.class,ownerId);
        Integer tasks=db.queryForObject("select count(*) from application_execution_tasks where draft_id in (select id from application_drafts where user_id=?) and status in ('QUEUED','PENDING','RUNNING','SUBMITTING','UNCERTAIN')",Integer.class,ownerId);
        if(active>0||tasks>0)throw new ResponseStatusException(HttpStatus.CONFLICT,"An application action is running or has an uncertain outcome. Resolve it before deleting your account.");
        db.update("delete from application_execution_tasks where draft_id in (select id from application_drafts where user_id=?)",ownerId);
        db.update("delete from application_preparation_events where draft_id in (select id from application_drafts where user_id=?)",ownerId);
        db.update("delete from application_drafts where user_id=?",ownerId);
        db.update("delete from application_events where application_id in (select id from applications where user_id=?)",ownerId);
        for(String table:List.of("applications","workspace_items","cover_letters","interview_preparation","job_user_states","job_matches","application_identities","product_insight_preferences","product_usage_events","product_feedback"))db.update("delete from "+table+" where user_id=?",ownerId);
        // Remove self references in one owner-scoped statement before deleting resume rows.
        db.update("update resumes set base_resume_id=null where user_id=?",ownerId);db.update("delete from resumes where user_id=?",ownerId);
        for(String table:List.of("educations","experiences","projects","skills","preferences"))db.update("delete from "+table+" where profile_id in (select id from candidate_profiles where user_id=?)",ownerId);
        db.update("delete from candidate_profiles where user_id=?",ownerId);
        db.update("delete from auth_refresh_tokens where session_id in (select id from auth_sessions where user_id=?)",ownerId);
        for(String table:List.of("auth_sessions","account_action_tokens","outbound_emails"))db.update("delete from "+table+" where user_id=?",ownerId);
        db.update("delete from users where id=?",ownerId);
        db.update("insert into account_deletion_receipts(id,former_user_id,deleted_at) values (?,?,?)",UUID.randomUUID().toString(),ownerId,java.sql.Timestamp.from(Instant.now()));em.clear();
    }
    @Transactional
    @org.springframework.scheduling.annotation.Scheduled(initialDelay=3600000,fixedDelay=86400000)
    public void pruneDeletionReceipts(){db.update("delete from account_deletion_receipts where deleted_at<?",java.sql.Timestamp.from(Instant.now().minus(java.time.Duration.ofDays(30))));}
}
