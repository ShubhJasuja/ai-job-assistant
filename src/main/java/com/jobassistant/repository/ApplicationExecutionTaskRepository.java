package com.jobassistant.repository;
import com.jobassistant.entity.ApplicationExecutionTask;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;
import java.time.LocalDateTime;
public interface ApplicationExecutionTaskRepository extends JpaRepository<ApplicationExecutionTask,String> {
    Optional<ApplicationExecutionTask> findFirstByStatusOrderByCreatedAtAsc(String status);
    List<ApplicationExecutionTask> findByStatusInAndLeaseUntilBefore(Collection<String> status,LocalDateTime now);
    long countByDraftUserIdAndStatusIn(Long user,Collection<String> states);
    long countByStatusIn(Collection<String> states);
    void deleteByDraftId(Long draft);
    @Modifying(clearAutomatically=true,flushAutomatically=true)
    @Query("update ApplicationExecutionTask t set t.status='RUNNING' where t.id=:id and t.status='QUEUED' and t.cancelled=false")
    int claim(@Param("id") String id);
}
