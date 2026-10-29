package com.jobassistant.repository;
import com.jobassistant.entity.BrowserAutofillExport;
import org.springframework.data.jpa.repository.*;
import java.util.Optional;

public interface BrowserAutofillExportRepository extends JpaRepository<BrowserAutofillExport,String>{
    java.util.List<BrowserAutofillExport> findByUserIdOrderByCreatedAtDesc(Long userId,org.springframework.data.domain.Pageable limit);
    @Modifying @Query("delete from BrowserAutofillExport e where e.createdAt<:cutoff") int prune(java.time.Instant cutoff);
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from BrowserAutofillExport e where e.id=:id and e.user.id=:owner")
    Optional<BrowserAutofillExport> owned(String id,Long owner);
}
