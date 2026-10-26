package com.jobassistant.repository;
import com.jobassistant.entity.JobOrigin;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.Optional;
public interface JobOriginRepository extends JpaRepository<JobOrigin,Long>{
    Optional<JobOrigin> findBySourceAndSourceJobId(String source,String sourceJobId);
    @Modifying(clearAutomatically=true,flushAutomatically=true)
    @Query("UPDATE JobOrigin o SET o.available=false WHERE o.source=:source AND o.available=true AND (:partition = '' OR LOCATE(CONCAT(:partition, ':'),o.sourceJobId)=1) AND (o.lastSeenAt IS NULL OR o.lastSeenAt<:checked)")
    int closeMissing(@Param("source")String source,@Param("partition")String partition,@Param("checked")LocalDateTime checked);
}
