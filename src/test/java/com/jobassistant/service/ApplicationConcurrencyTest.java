package com.jobassistant.service;
import com.jobassistant.entity.*;
import com.jobassistant.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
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
    @Autowired PlatformTransactionManager transactions;

    @Test @Transactional(propagation=Propagation.NOT_SUPPORTED)
    void notesPatchWaitsForAStatusChangeAndKeepsOtherDetails() throws Exception {
        var user=users.saveAndFlush(User.builder().email("patch-"+UUID.randomUUID()+"@example.test").passwordHash("test").name("Test").build());
        var job=jobs.saveAndFlush(Job.builder().title("Patch fixture").company("Test").location("India").source("fixture").sourceJobId(UUID.randomUUID().toString()).build());
        Long owner=user.getId(), application=service.create(job.getId(),owner).getId();
        var date=java.time.LocalDate.of(2030,1,4);
        service.updateDetails(application,owner,new ApplicationService.DetailsRequest("Before",date,"Recruiter","Priority"));
        var json=new com.fasterxml.jackson.databind.ObjectMapper();
        var notesOnly=json.readValue("{\"notes\":\"After\"}",ApplicationService.DetailsRequest.class);
        var status=new com.jobassistant.dto.UpdateStatusRequest();
        status.setNewStatus(com.jobassistant.enums.ApplicationStatus.SHORTLISTED);
        var started=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var patchStarted=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var statusWrite=pool.submit(() -> new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx -> {
                service.updateStatus(application,status,owner);
                started.countDown();
                try { if(!release.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("Patch fixture timed out"); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException(e); }
            }));
            try {
                assertTrue(started.await(10,TimeUnit.SECONDS));
                var patch=pool.submit(() -> {patchStarted.countDown();return service.updateDetails(application,owner,notesOnly);});
                assertTrue(patchStarted.await(10,TimeUnit.SECONDS));
                assertThrows(TimeoutException.class, () -> patch.get(300,TimeUnit.MILLISECONDS));
                release.countDown();
                statusWrite.get(10,TimeUnit.SECONDS);
                var saved=patch.get(10,TimeUnit.SECONDS);
                assertEquals(com.jobassistant.enums.ApplicationStatus.SHORTLISTED,saved.getStatus());
                assertEquals("After",saved.getNotes());
                assertEquals(date,saved.getFollowUpDate());
                assertEquals("Recruiter",saved.getRecruiter());
                assertEquals("Priority",saved.getTags());
            } finally {release.countDown();}
        }
        var clear=json.readValue("{\"recruiter\":null}",ApplicationService.DetailsRequest.class);
        assertNull(service.updateDetails(application,owner,clear).getRecruiter());
        assertEquals("After",service.getDetails(application,owner).getNotes());
        assertEquals(com.jobassistant.enums.ApplicationStatus.SHORTLISTED,service.getDetails(application,owner).getStatus());
        assertTrue(service.getEventHistory(application,owner).stream().allMatch(event ->
            event.getFromStatus()!=com.jobassistant.enums.ApplicationStatus.SHORTLISTED
                || event.getToStatus()==com.jobassistant.enums.ApplicationStatus.SHORTLISTED));
    }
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
