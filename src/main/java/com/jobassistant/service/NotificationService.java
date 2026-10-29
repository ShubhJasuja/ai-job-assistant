package com.jobassistant.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

/** Explicit opt-in. One bounded daily message, with weekly search digests if selected. */
@Service @Transactional
public class NotificationService {
    public record Input(@Pattern(regexp="OFF|DAILY|WEEKLY") @NotNull String frequency,boolean reminders,@NotBlank @Size(max=80) String timeZone){}
    public record View(String frequency,boolean reminders,String timeZone,boolean emailAvailable,boolean emailVerified,Instant nextRunAt,String lastError){}
    private final NotificationPreferenceRepository preferences;private final UserRepository users;private final WorkspaceItemRepository items;
    private final ApplicationRepository applications;private final JobService jobs;private final AccountMailService mail;private final CurrentUserService current;
    private final JdbcTemplate db;private final ObjectMapper json;
    public NotificationService(NotificationPreferenceRepository preferences,UserRepository users,WorkspaceItemRepository items,ApplicationRepository applications,JobService jobs,AccountMailService mail,CurrentUserService current,JdbcTemplate db,ObjectMapper json){this.preferences=preferences;this.users=users;this.items=items;this.applications=applications;this.jobs=jobs;this.mail=mail;this.current=current;this.db=db;this.json=json;}
    @Transactional(readOnly=true) public View get(){var owner=current.getCurrentUser();var p=preferences.findById(owner.getId()).orElse(null);return p==null?new View("OFF",false,"UTC",mail.available(),owner.getEmailVerifiedAt()!=null,null,null):view(p);}
    public View save(Input input){
        try{ZoneId.of(input.timeZone());}catch(Exception invalid){throw problem(422,"Choose a valid time zone, such as Asia/Kolkata or UTC.");}
        var owner=users.findForApplicationCreation(current.getCurrentUserId()).orElseThrow();
        if(!"OFF".equals(input.frequency())){
            if(!mail.available())throw problem(503,"Email delivery is not configured. Your saved searches still work in the application.");
            if(owner.getEmailVerifiedAt()==null)throw problem(422,"Verify your account email in Settings before enabling notifications.");
            if(items.countByUserIdAndKind(owner.getId(),WorkspaceItem.Kind.SAVED_SEARCH)>100)throw problem(422,"Retain at most 100 saved searches before enabling delivery.");
            for(var search:items.findByUserIdAndKindOrderByIdAsc(owner.getId(),WorkspaceItem.Kind.SAVED_SEARCH,PageRequest.of(0,100)))SavedJobSearch.read(json,search.getContent());
        }
        var p=preferences.findById(owner.getId()).orElse(null);if(p==null){p=new NotificationPreference();p.setUser(owner);}
        if("OFF".equals(p.getFrequency())&&!"OFF".equals(input.frequency())){p.setEnabledAt(Instant.now());p.setInitialJobId(maxJob());p.setNextRunAt(Instant.now());p.setNextSearchAt(Instant.now());p.setLastSearchId(0);db.update("delete from notification_search_cursors where user_id=?",owner.getId());}
        p.setFrequency(input.frequency());p.setReminders(input.reminders());p.setTimeZone(input.timeZone());p.setLastError(null);
        if("OFF".equals(input.frequency()))cancel(owner.getId());return view(preferences.saveAndFlush(p));
    }
    public void unsubscribe(String token){
        Long owner;try{owner=mail.notificationUnsubscribeOwner(token);}catch(IllegalArgumentException invalid){throw problem(400,"This unsubscribe link is invalid.");}
        users.findForApplicationCreation(owner);preferences.findById(owner).ifPresent(p->{p.setFrequency("OFF");p.setReminders(false);});cancel(owner);
    }
    private void cancel(Long owner){db.update("update outbound_emails set state='CANCELLED',encrypted_body=null where user_id=? and state='PENDING' and deduplication_key like 'notification:%'",owner);}
    @Transactional(readOnly=true) public List<Long> due(){return mail.available()?preferences.due(Instant.now(),PageRequest.of(0,10)):List.of();}
    public void process(Long ownerId){
        var owner=users.findForApplicationCreation(ownerId).orElse(null);if(owner==null)return;
        var p=preferences.findById(ownerId).orElse(null);Instant now=Instant.now();
        if(p==null||"OFF".equals(p.getFrequency())||p.getNextRunAt().isAfter(now)||!mail.available())return;
        if(owner.getEmailVerifiedAt()==null){p.setLastError("Email verification is required before delivery.");p.setNextRunAt(now.plus(Duration.ofDays(1)));return;}
        List<String> lines=new ArrayList<>();p.setLastError(null);
        if(!p.getNextSearchAt().isAfter(now)){
            long through=maxJob();var searches=items.findByUserIdAndKindOrderByIdAsc(ownerId,WorkspaceItem.Kind.SAVED_SEARCH,PageRequest.of(0,100));
            var ordered=new ArrayList<WorkspaceItem>();searches.stream().filter(item->item.getId()>p.getLastSearchId()).forEach(ordered::add);searches.stream().filter(item->item.getId()<=p.getLastSearchId()).forEach(ordered::add);
            for(var item:ordered){
                if(lines.size()>=20)break;
                SavedJobSearch search;try{search=SavedJobSearch.read(json,item.getContent());}catch(ResponseStatusException invalid){p.setLastError("A saved search needs its filters corrected before alerts can evaluate it.");continue;}
                var cursors=db.queryForList("select last_job_id from notification_search_cursors where search_id=? and user_id=?",Long.class,item.getId(),ownerId);
                long cursor=cursors.isEmpty()?p.getInitialJobId():cursors.getFirst();
                var since=LocalDateTime.ofInstant(p.getEnabledAt(),ZoneId.systemDefault());if(item.getCreatedAt().isAfter(since))since=item.getCreatedAt();
                var candidates=jobs.alertCandidates(search,ownerId,cursor,through,since);int consumed=0;
                for(var job:candidates){if(lines.size()>=20)break;cursor=job.getId();consumed++;String key="search:"+item.getId()+":"+job.getId();if(record(ownerId,key))lines.add("New in Pathwise · "+oneLine(item.getTitle())+"\n"+oneLine(job.getTitle())+" · "+oneLine(job.getCompany())+" · "+oneLine(job.getLocation())+"\nPay: "+(job.getSalaryDisplay()==null?"Not disclosed":oneLine(job.getSalaryDisplay())));}
                if(consumed==candidates.size()&&candidates.size()<21)cursor=through;
                if(cursors.isEmpty())db.update("insert into notification_search_cursors(search_id,user_id,last_job_id) values(?,?,?)",item.getId(),ownerId,cursor);else db.update("update notification_search_cursors set last_job_id=? where search_id=? and user_id=?",cursor,item.getId(),ownerId);
                p.setLastSearchId(item.getId());
            }
            p.setNextSearchAt(now.plus(Duration.ofDays("WEEKLY".equals(p.getFrequency())?7:1)));
        }
        if(p.isReminders()){
            var today=LocalDate.now(ZoneId.of(p.getTimeZone()));int reminderEnd=lines.size()+10;
            var sinceDate=LocalDate.ofInstant(p.getEnabledAt(),ZoneId.of(p.getTimeZone()));
            for(var item:items.dueNotifications(ownerId,sinceDate,today,PageRequest.of(0,10)))if(lines.size()<reminderEnd&&record(ownerId,"reminder:"+item.getId()+":"+item.getDueDate()))lines.add("Reminder · "+oneLine(item.getTitle())+"\nDue "+item.getDueDate());
            for(var application:applications.dueNotifications(ownerId,sinceDate,today,PageRequest.of(0,10)))if(lines.size()<reminderEnd&&record(ownerId,"followup:"+application.getId()+":"+application.getFollowUpDate()))lines.add("Application follow-up · "+oneLine(application.getJob().getTitle())+" at "+oneLine(application.getJob().getCompany())+"\nDue "+application.getFollowUpDate());
        }
        if(!lines.isEmpty())mail.enqueue(owner,"Your Pathwise opportunities and reminders",String.join("\n\n",lines)+"\n\nOpen your saved searches and application tracker:\n"+mail.origin()+"/#Saved%20searches\n\nNew in Pathwise means newly collected inventory, not necessarily newly published by the employer. Up to 20 job matches and 10 reminders are included; remaining matches continue in later digests.\n\nStop these emails:\n"+mail.origin()+"/#account/unsubscribe/"+mail.notificationUnsubscribeToken(ownerId),"notification:"+UUID.randomUUID(),now.plus(Duration.ofDays(2)));
        p.setNextRunAt(now.plus(Duration.ofDays(1)));
    }
    public void failed(Long owner){db.update("update notification_preferences set next_run_at=?,last_error=? where user_id=? and frequency<>'OFF'",java.sql.Timestamp.from(Instant.now().plus(Duration.ofMinutes(15))),"Delivery preparation failed. It will retry automatically; your searches are preserved.",owner);}
    private boolean record(Long owner,String key){if(db.queryForObject("select count(*) from notification_deliveries where user_id=? and event_key=?",Integer.class,owner,key)>0)return false;db.update("insert into notification_deliveries(id,user_id,event_key,created_at) values(?,?,?,?)",UUID.randomUUID().toString(),owner,key,java.sql.Timestamp.from(Instant.now()));return true;}
    private long maxJob(){Long result=db.queryForObject("select coalesce(max(id),0) from jobs",Long.class);return result==null?0:result;}
    private String oneLine(String value){String text=Objects.toString(value,"").replaceAll("[\\p{Cntrl}\\s]+"," ").trim();return text.length()>255?text.substring(0,255):text;}
    private View view(NotificationPreference p){long failed=db.queryForObject("select count(*) from outbound_emails where user_id=? and deduplication_key like 'notification:%' and state='FAILED' and created_at>=?",Long.class,p.getUserId(),java.sql.Timestamp.from(Instant.now().minus(Duration.ofDays(1))));return new View(p.getFrequency(),p.isReminders(),p.getTimeZone(),mail.available(),p.getUser().getEmailVerifiedAt()!=null,p.getNextRunAt(),failed>0?"An email could not be delivered after retries. Your matches and reminders remain available in the application.":p.getLastError());}
    private ResponseStatusException problem(int status,String message){return new ResponseStatusException(HttpStatus.valueOf(status),message);}
}
