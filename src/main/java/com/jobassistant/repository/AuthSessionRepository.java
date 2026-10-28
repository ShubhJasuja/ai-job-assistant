package com.jobassistant.repository;
import com.jobassistant.entity.AuthSession;
import org.springframework.data.jpa.repository.*;
import java.time.Instant;

public interface AuthSessionRepository extends JpaRepository<AuthSession,String> {
    java.util.List<AuthSession> findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByCreatedAtAsc(Long userId,Instant now);
    boolean existsByIdAndUserEmailAndRevokedAtIsNullAndExpiresAtAfter(String id,String email,Instant now);
    @Modifying @Query("update AuthSession s set s.revokedAt=:now where s.user.id=:userId and s.revokedAt is null")
    int revokeAll(@org.springframework.data.repository.query.Param("userId") Long userId,@org.springframework.data.repository.query.Param("now") Instant now);
    @Modifying @Query("delete from AuthSession s where s.expiresAt<:cutoff")
    int deleteExpiredBefore(@org.springframework.data.repository.query.Param("cutoff") Instant cutoff);
}
