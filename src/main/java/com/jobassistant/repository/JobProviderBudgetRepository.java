package com.jobassistant.repository;
import com.jobassistant.entity.JobProviderBudget;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
public interface JobProviderBudgetRepository extends JpaRepository<JobProviderBudget,String>{
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from JobProviderBudget b where b.id=:id") Optional<JobProviderBudget> lock(@Param("id")String id);
}
