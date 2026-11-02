package com.jobassistant.service;

import com.jobassistant.entity.*;
import com.jobassistant.repository.UserRepository;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.*;
import java.util.*;

/** Optional first-party measurement; never records document, job, URL or credential content. */
@Service
public class ProductInsightService {
    @PersistenceContext private EntityManager em;
    private final UserRepository users;private final CurrentUserService current;private final TransactionTemplate tx;
    public ProductInsightService(UserRepository users,CurrentUserService current,org.springframework.transaction.PlatformTransactionManager manager){this.users=users;this.current=current;tx=new TransactionTemplate(manager);}
    public record View(boolean enabled,long retainedEvents,List<FeedbackView> feedback){}
    public record FeedbackView(String id,String category,String message,Instant createdAt){}
    public record ExportEvent(Long owner){}
    public record ProfileEvent(Long owner){}
    private User lock(Long owner){return users.findForApplicationCreation(owner).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Account not found."));}
    public View get(){Long owner=current.getCurrentUserId();return tx.execute(status->view(owner));}
    public boolean consent(){Long owner=current.getCurrentUserId();return tx.execute(status->{var preference=em.find(ProductInsightPreference.class,owner);return preference!=null&&preference.isEnabled();});}
    public List<FeedbackView> review(){return tx.execute(status->em.createQuery("select f from ProductFeedback f order by f.createdAt desc",ProductFeedback.class).setMaxResults(50).getResultList().stream().map(f->new FeedbackView(f.getId(),f.getCategory(),f.getMessage(),f.getCreatedAt())).toList());}
    private View view(Long owner){var preference=em.find(ProductInsightPreference.class,owner);var feedback=em.createQuery("select f from ProductFeedback f where f.user.id=:owner order by f.createdAt desc",ProductFeedback.class).setParameter("owner",owner).setMaxResults(20).getResultList().stream().map(f->new FeedbackView(f.getId(),f.getCategory(),f.getMessage(),f.getCreatedAt())).toList();long count=em.createQuery("select count(e) from ProductUsageEvent e where e.user.id=:owner",Long.class).setParameter("owner",owner).getSingleResult();return new View(preference!=null&&preference.isEnabled(),count,feedback);}
    public View consent(boolean enabled){Long owner=current.getCurrentUserId();return tx.execute(status->{var user=lock(owner);var preference=em.find(ProductInsightPreference.class,owner);if(preference==null){preference=new ProductInsightPreference();preference.setUser(user);preference.setUserId(owner);em.persist(preference);}preference.setEnabled(enabled);preference.setUpdatedAt(Instant.now());if(!enabled)em.createQuery("delete from ProductUsageEvent e where e.user.id=:owner").setParameter("owner",owner).executeUpdate();return view(owner);});}
    public View feedback(String category,String message){Long owner=current.getCurrentUserId();return tx.execute(status->{var user=lock(owner);long count=em.createQuery("select count(f) from ProductFeedback f where f.user.id=:owner",Long.class).setParameter("owner",owner).getSingleResult();if(count>=20)throw new ResponseStatusException(HttpStatus.CONFLICT,"You have 20 saved feedback messages. Delete one before adding another.");var feedback=new ProductFeedback();feedback.setId(UUID.randomUUID().toString());feedback.setUser(user);feedback.setCategory(category);feedback.setMessage(message.strip());feedback.setCreatedAt(Instant.now());em.persist(feedback);em.flush();return view(owner);});}
    public View remove(String id){Long owner=current.getCurrentUserId();return tx.execute(status->{lock(owner);int removed=em.createQuery("delete from ProductFeedback f where f.id=:id and f.user.id=:owner").setParameter("id",id).setParameter("owner",owner).executeUpdate();if(removed==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Feedback not found.");return view(owner);});}
    public void visit(){record(current.getCurrentUserId(),"VISIT");}
    @org.springframework.context.event.EventListener
    public void exported(ExportEvent event){record(event.owner(),"RESUME_EXPORT");}
    @org.springframework.context.event.EventListener
    public void profileConfirmed(ProfileEvent event){record(event.owner(),"PROFILE_CONFIRMED");}
    private void record(Long owner,String kind){try{tx.executeWithoutResult(status->{var user=lock(owner);var preference=em.find(ProductInsightPreference.class,owner);if(preference==null||!preference.isEnabled())return;LocalDate day=LocalDate.now(ZoneOffset.UTC);long count=em.createQuery("select count(e) from ProductUsageEvent e where e.user.id=:owner and e.kind=:kind and e.eventDay=:day",Long.class).setParameter("owner",owner).setParameter("kind",kind).setParameter("day",day).getSingleResult();if(count==0){var event=new ProductUsageEvent();event.setId(UUID.randomUUID().toString());event.setUser(user);event.setKind(kind);event.setEventDay(day);em.persist(event);}});}catch(RuntimeException unavailable){org.slf4j.LoggerFactory.getLogger(getClass()).warn("Optional product usage recording unavailable; the user operation was preserved.");}}
    public Map<String,Long> metrics(){return tx.execute(status->{long participants=em.createQuery("select count(p) from ProductInsightPreference p where p.enabled=true",Long.class).getSingleResult();long visitors=em.createQuery("select count(distinct e.user.id) from ProductUsageEvent e where e.kind='VISIT'",Long.class).getSingleResult();long activated=em.createQuery("select count(distinct e.user.id) from ProductUsageEvent e where e.kind='PROFILE_CONFIRMED'",Long.class).getSingleResult();long exporters=em.createQuery("select count(distinct e.user.id) from ProductUsageEvent e where e.kind='RESUME_EXPORT'",Long.class).getSingleResult();long returning=((Number)em.createNativeQuery("select count(*) from (select user_id from product_usage_events where kind='VISIT' group by user_id having count(*)>1) returning_accounts").getSingleResult()).longValue();long feedback=em.createQuery("select count(f) from ProductFeedback f",Long.class).getSingleResult();return Map.of("optedInAccounts",participants,"visitedAccounts",visitors,"confirmedProfileAccounts",activated,"exportedAccounts",exporters,"returnedOnLaterUtcDay",returning,"feedbackMessages",feedback);});}
    @org.springframework.scheduling.annotation.Scheduled(initialDelay=3600000,fixedDelay=86400000)
    public void prune(){tx.executeWithoutResult(status->{em.createQuery("delete from ProductUsageEvent e where e.eventDay<:before").setParameter("before",LocalDate.now(ZoneOffset.UTC).minusDays(90)).executeUpdate();em.createQuery("delete from ProductFeedback f where f.createdAt<:before").setParameter("before",Instant.now().minus(Duration.ofDays(180))).executeUpdate();});}
}
