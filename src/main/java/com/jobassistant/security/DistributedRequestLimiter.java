package com.jobassistant.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** One atomic, expiring counter shared by every API instance. Keys contain no raw identity. */
@Component
@ConditionalOnProperty(name="request-limits.distributed-enabled",havingValue="true")
public class DistributedRequestLimiter {
    public record Decision(boolean available,boolean allowed,int retryAfterSeconds){}
    private final StringRedisTemplate redis;
    private final long windowMs;
    private static final DefaultRedisScript<List> COUNTER=new DefaultRedisScript<>("local n=redis.call('INCR',KEYS[1]); if n==1 then redis.call('PEXPIRE',KEYS[1],ARGV[1]) end; return {n,redis.call('PTTL',KEYS[1])}",List.class);
    @org.springframework.beans.factory.annotation.Autowired
    public DistributedRequestLimiter(StringRedisTemplate redis){this(redis,60000);}
    DistributedRequestLimiter(StringRedisTemplate redis,long windowMs){this.redis=redis;this.windowMs=windowMs;}
    public Decision admit(String identity,int limit){
        return admit(identity,limit,windowMs);
    }
    public Decision admit(String identity,int limit,long periodMs){
        try{
            String digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8)));
            List<?> result=redis.execute(COUNTER,List.of("pathwise:limits:v1:"+digest),String.valueOf(periodMs));
            if(result==null||result.size()!=2)throw new IllegalStateException("Limiter result unavailable");
            long count=((Number)result.get(0)).longValue(),ttl=((Number)result.get(1)).longValue();
            return new Decision(true,count<=limit,(int)Math.max(1,Math.min((periodMs+999)/1000,(ttl+999)/1000)));
        }catch(Exception unavailable){return new Decision(false,false,5);}
    }
}
