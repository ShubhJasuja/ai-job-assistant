package com.jobassistant.security;

import org.junit.jupiter.api.*;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

@Testcontainers
class DistributedRequestLimiterTest {
    @Container static final GenericContainer<?> container=new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    LettuceConnectionFactory connection;
    StringRedisTemplate redis;
    @BeforeEach void connect(){connection=new LettuceConnectionFactory(container.getHost(),container.getMappedPort(6379));connection.afterPropertiesSet();connection.start();redis=new StringRedisTemplate(connection);redis.afterPropertiesSet();}
    @AfterEach void close(){connection.destroy();}
    @Test void separateInstancesShareOneAtomicWindow()throws Exception{
        var first=new DistributedRequestLimiter(redis);var second=new DistributedRequestLimiter(redis);
        String identity="auth:user:owned-"+UUID.randomUUID()+"@example.test";var start=new CountDownLatch(1);List<Future<Boolean>> results=new ArrayList<>();
        try(var pool=Executors.newFixedThreadPool(8)){
            for(int i=0;i<16;i++){var limiter=i%2==0?first:second;results.add(pool.submit(()->{start.await();return limiter.admit(identity,5).allowed();}));}
            start.countDown();int allowed=0;for(var result:results)if(result.get(10,TimeUnit.SECONDS))allowed++;assertThat(allowed).isEqualTo(5);
        }
        assertThat(second.admit("auth:user:"+UUID.randomUUID(),5).allowed()).isTrue();
        assertThat(redis.keys("pathwise:limits:v1:*")).allMatch(key->!key.contains("@example.test")&&!key.contains("owned-"));
    }
    @Test void countersExpireAndUnavailableStoresAreExplicit()throws Exception{
        var limiter=new DistributedRequestLimiter(redis,100);String identity="fixture:"+UUID.randomUUID();
        assertThat(limiter.admit(identity,1).allowed()).isTrue();assertThat(limiter.admit(identity,1).allowed()).isFalse();
        Thread.sleep(160);assertThat(limiter.admit(identity,1).allowed()).isTrue();
        connection.destroy();assertThat(limiter.admit(identity,1).available()).isFalse();
    }
}
