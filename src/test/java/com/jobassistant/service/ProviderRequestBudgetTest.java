package com.jobassistant.service;
import com.jobassistant.repository.JobProviderBudgetRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest @ActiveProfiles("test") @Import(ProviderRequestBudget.class) @Transactional(propagation=Propagation.NOT_SUPPORTED)
class ProviderRequestBudgetTest {
    @Autowired ProviderRequestBudget budget;@Autowired JobProviderBudgetRepository repository;@Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Test void concurrentClaimsCannotExceedThePersistentAllowance()throws Exception{
        String id=UUID.randomUUID().toString();budget.reserve(id,3);var workers=Executors.newFixedThreadPool(6);
        try{List<Callable<Boolean>> calls=java.util.stream.IntStream.range(0,6).mapToObj(n->(Callable<Boolean>)()->{try{budget.reserve(id,3);return true;}catch(IllegalStateException exhausted){assertThat(exhausted.getMessage()).contains("budget exhausted");return false;}}).toList();long accepted=0;for(var result:workers.invokeAll(calls))if(result.get())accepted++;assertThat(accepted).isEqualTo(2);assertThat(new ProviderRequestBudget(repository,transactions).used(id)).isEqualTo(3);}finally{workers.shutdownNow();}
    }
    @Test void cooldownAndRotatingQueryPositionSurviveServiceRecreation(){String id=UUID.randomUUID().toString();assertThat(budget.nextQuery(id)).isZero();assertThat(budget.nextQuery(id)).isEqualTo(1);budget.defer(id,Instant.now().plusSeconds(120));var restarted=new ProviderRequestBudget(repository,transactions);assertThatThrownBy(()->restarted.reserve(id,50)).hasMessageContaining("cooldown");assertThat(restarted.used(id)).isZero();assertThat(restarted.nextQuery(id)).isEqualTo(2);}
}
