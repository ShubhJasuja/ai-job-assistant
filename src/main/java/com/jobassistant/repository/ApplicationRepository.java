package com.jobassistant.repository;

import com.jobassistant.entity.Application;
import com.jobassistant.entity.Job;
import com.jobassistant.entity.User;
import com.jobassistant.enums.ApplicationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for Application entity.
 * Allows querying applications by user, job, and status.
 */
@Repository
public interface ApplicationRepository extends JpaRepository<Application, Long> {
    @Query(value="SELECT a.* FROM applications a WHERE a.user_id=:owner AND a.status NOT IN ('REJECTED','WITHDRAWN','OFFER') AND a.follow_up_date BETWEEN :since AND :today AND NOT EXISTS (SELECT 1 FROM notification_deliveries d WHERE d.user_id=:owner AND d.event_key=concat('followup:',cast(a.id as varchar),':',cast(a.follow_up_date as varchar))) ORDER BY a.follow_up_date,a.id",nativeQuery=true)
    List<Application> dueNotifications(Long owner,java.time.LocalDate since,java.time.LocalDate today,Pageable limit);

    Optional<Application> findByUserIdAndJobId(Long userId, Long jobId);

    Page<Application> findByUserId(Long userId, Pageable pageable);

    Page<Application> findByUserIdAndStatus(Long userId, ApplicationStatus status, Pageable pageable);

    List<Application> findByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, ApplicationStatus status);

    @Query("SELECT a FROM Application a WHERE a.user.id = :userId " +
            "ORDER BY a.updatedAt DESC")
    List<Application> findRecentByUserId(@Param("userId") Long userId);
}
