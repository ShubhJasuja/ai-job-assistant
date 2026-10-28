package com.jobassistant.repository;

import com.jobassistant.entity.OutboundEmail;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Pageable;
import java.time.Instant;
import java.util.List;

public interface OutboundEmailRepository extends JpaRepository<OutboundEmail,String> {
    @Modifying @Query("update OutboundEmail m set m.state='EXPIRED',m.encryptedBody=null where m.state='PENDING' and m.expiresAt<:now")
    int expirePending(@Param("now") Instant now);
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from OutboundEmail m where m.state='PENDING' and m.nextAttemptAt<=:now order by m.createdAt")
    List<OutboundEmail> lockDue(@Param("now") Instant now,Pageable page);
    @Modifying @Query("delete from OutboundEmail m where m.createdAt<:cutoff and m.state<>'PENDING'")
    int deleteOld(@Param("cutoff") Instant cutoff);
}
