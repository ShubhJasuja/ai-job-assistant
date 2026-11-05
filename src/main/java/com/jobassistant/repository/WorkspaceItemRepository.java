package com.jobassistant.repository;
import com.jobassistant.entity.WorkspaceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface WorkspaceItemRepository extends JpaRepository<WorkspaceItem,Long> {
    long countByUserIdAndKind(Long userId,WorkspaceItem.Kind kind);
    List<WorkspaceItem> findByUserIdAndKindOrderByIdAsc(Long userId,WorkspaceItem.Kind kind,org.springframework.data.domain.Pageable limit);
    @org.springframework.data.jpa.repository.Query(value="SELECT w.* FROM workspace_items w WHERE w.user_id=:owner AND w.kind='REMINDER' AND w.deleted_at IS NULL AND w.due_date BETWEEN :since AND :today AND NOT EXISTS (SELECT 1 FROM notification_deliveries d WHERE d.user_id=:owner AND d.event_key=concat('reminder:',cast(w.id as varchar),':',cast(w.due_date as varchar))) ORDER BY w.due_date,w.id",nativeQuery=true)
    List<WorkspaceItem> dueNotifications(Long owner,java.time.LocalDate since,java.time.LocalDate today,org.springframework.data.domain.Pageable limit);
    @org.springframework.data.jpa.repository.Query(value="SELECT * FROM workspace_items WHERE user_id=:user AND kind='RESUME_VERSION' AND deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 50",nativeQuery=true)
    List<WorkspaceItem> deletedVersions(@org.springframework.data.repository.query.Param("user") Long user);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query(value="UPDATE workspace_items SET deleted_at=NULL,revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND user_id=:user AND kind='RESUME_VERSION' AND deleted_at IS NOT NULL",nativeQuery=true)
    int restoreVersion(@org.springframework.data.repository.query.Param("id")Long id,@org.springframework.data.repository.query.Param("user")Long user);
    List<WorkspaceItem> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<WorkspaceItem> findByIdAndUserId(Long id, Long userId);
    Optional<WorkspaceItem> findFirstByUserIdAndGenerationKeyOrderByIdDesc(Long userId, String generationKey);
}
