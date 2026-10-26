package com.jobassistant.repository;
import com.jobassistant.entity.ApplicationPreparationEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ApplicationPreparationEventRepository extends JpaRepository<ApplicationPreparationEvent,Long>{
    void deleteByDraftId(Long draft);
    List<ApplicationPreparationEvent> findByDraftIdOrderByIdAsc(Long draftId);
}
