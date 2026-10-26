package com.jobassistant.service;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest @ActiveProfiles("test") @Import(ApplicationService.class)
class ApplicationConcurrencyTest {
    @Autowired ApplicationService service;
    @Autowired UserRepository users;
    @Autowired JobRepository jobs;
    @Autowired ApplicationRepository applications;
    @Autowired ApplicationEventRepository events;
    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void concurrentCreatesReturnOneApplicationAndOneEvent() throws Exception {
        var user=users.saveAndFlush(User.builder().email("concurrent-"+UUID.randomUUID()+"@example.test").passwordHash("test").name("Test").build());
        var job=jobs.saveAndFlush(Job.builder().title("Concurrency fixture").company("Test").location("India").source("fixture").sourceJobId(UUID.randomUUID().toString()).isActive(true).build());
        var gate=new CountDownLatch(1);var ids=new HashSet<Long>();
        try(var pool=Executors.newFixedThreadPool(6)) {
            List<Future<Long>> futures=new ArrayList<>();
            for(int i=0;i<6;i++)futures.add(pool.submit(()->{gate.await();return service.create(job.getId(),user.getId()).getId();}));
            gate.countDown();for(var future:futures)ids.add(future.get(20,TimeUnit.SECONDS));
        }
        assertEquals(1,ids.size());
        assertEquals(1,applications.findByUserId(user.getId()).size());
        assertEquals(1,events.findByApplicationId(ids.iterator().next(),org.springframework.data.domain.PageRequest.of(0,10)).getTotalElements());
    }
}
