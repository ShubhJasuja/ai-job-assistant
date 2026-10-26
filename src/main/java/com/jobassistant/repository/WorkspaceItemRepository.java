package com.jobassistant.repository;
import com.jobassistant.entity.WorkspaceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface WorkspaceItemRepository extends JpaRepository<WorkspaceItem,Long> {
    @org.springframework.data.jpa.repository.Query(value="SELECT * FROM workspace_items WHERE user_id=:user AND kind='RESUME_VERSION' AND deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 50",nativeQuery=true)
    List<WorkspaceItem> deletedVersions(@org.springframework.data.repository.query.Param("user") Long user);
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically=true,flushAutomatically=true)
    @org.springframework.data.jpa.repository.Query(value="UPDATE workspace_items SET deleted_at=NULL,revision=revision+1,updated_at=CURRENT_TIMESTAMP WHERE id=:id AND user_id=:user AND kind='RESUME_VERSION' AND deleted_at IS NOT NULL",nativeQuery=true)
    int restoreVersion(@org.springframework.data.repository.query.Param("id")Long id,@org.springframework.data.repository.query.Param("user")Long user);
    List<WorkspaceItem> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<WorkspaceItem> findByIdAndUserId(Long id, Long userId);
}
