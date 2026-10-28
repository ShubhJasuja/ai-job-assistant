package com.jobassistant.repository;
import com.jobassistant.entity.AuthRefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AuthRefreshTokenRepository extends JpaRepository<AuthRefreshToken,String> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from AuthRefreshToken t where t.session.expiresAt<:cutoff")
    int deleteExpiredBefore(@org.springframework.data.repository.query.Param("cutoff") java.time.Instant cutoff);
}
