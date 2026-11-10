package com.jobassistant.repository;

import com.jobassistant.entity.AccountActionToken;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Optional;

public interface AccountActionTokenRepository extends JpaRepository<AccountActionToken,String> {
    boolean existsByUserIdAndPurposeAndCreatedAtAfter(Long userId,String purpose,Instant cutoff);
    boolean existsByUserIdAndPurposeAndConsumedAtIsNullAndExpiresAtAfter(Long userId,String purpose,Instant now);
    Optional<AccountActionToken> findFirstByUserIdAndPurposeAndConsumedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(Long userId,String purpose,Instant now);
    long countByUserIdAndPurposeAndCreatedAtAfter(Long userId,String purpose,Instant cutoff);
    @Modifying @Query("update AccountActionToken t set t.consumedAt=:now where t.user.id=:userId and t.purpose=:purpose and t.consumedAt is null")
    int consumeAll(@Param("userId") Long userId,@Param("purpose") String purpose,@Param("now") Instant now);
    @Modifying @Query("delete from AccountActionToken t where t.expiresAt<:cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
