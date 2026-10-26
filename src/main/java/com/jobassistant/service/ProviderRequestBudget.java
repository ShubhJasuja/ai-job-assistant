package com.jobassistant.service;
import com.jobassistant.entity.JobProviderBudget;
import com.jobassistant.repository.JobProviderBudgetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.function.Function;

@Service
public class ProviderRequestBudget {
    private final JobProviderBudgetRepository repository;private final PlatformTransactionManager transactions;
    public ProviderRequestBudget(JobProviderBudgetRepository repository,PlatformTransactionManager transactions){this.repository=repository;this.transactions=transactions;}
    private void ensure(String id){try{new TransactionTemplate(transactions).executeWithoutResult(s->{if(!repository.existsById(id))repository.saveAndFlush(new JobProviderBudget(id));});}catch(org.springframework.dao.DataIntegrityViolationException duplicate){if(!repository.existsById(id))throw duplicate;}}
    private <T>T locked(String id,Function<JobProviderBudget,T> action){ensure(id);return new TransactionTemplate(transactions).execute(s->{var budget=repository.lock(id).orElseThrow();T result=action.apply(budget);repository.saveAndFlush(budget);return result;});}
    public void reserve(String id,long limit){locked(id,b->{if(b.getNextAllowedAt()!=null&&Instant.now().isBefore(b.getNextAllowedAt()))throw new IllegalStateException("Provider cooldown is active");if(b.getUsedRequests()>=limit)throw new IllegalStateException("Configured provider request budget exhausted");b.setUsedRequests(b.getUsedRequests()+1);return null;});}
    public long nextQuery(String id){return locked(id,b->{long next=b.getNextQuery();b.setNextQuery(next+1);return next;});}
    public void defer(String id,Instant until){locked(id,b->{if(b.getNextAllowedAt()==null||until.isAfter(b.getNextAllowedAt()))b.setNextAllowedAt(until);return null;});}
    public long used(String id){return repository.findById(id).map(JobProviderBudget::getUsedRequests).orElse(0L);}
}
