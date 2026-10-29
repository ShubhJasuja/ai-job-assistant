package com.jobassistant.repository;
import com.jobassistant.entity.NotificationPreference;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.Pageable;
import java.time.Instant;
import java.util.*;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreference,Long>{
    @Query("select p.userId from NotificationPreference p where p.frequency<>'OFF' and p.nextRunAt<=:now order by p.nextRunAt")
    List<Long> due(Instant now,Pageable limit);
}
