package com.jobassistant.repository;

import com.jobassistant.entity.ApplicationDraft;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ApplicationDraftRepository extends JpaRepository<ApplicationDraft, Long> {

    List<ApplicationDraft> findByUserId(Long userId);

    Optional<ApplicationDraft> findByIdAndUserId(Long id, Long userId);
    Optional<ApplicationDraft> findByUserIdAndJobId(Long userId,Long jobId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select d from ApplicationDraft d where d.id=:id and d.user.id=:userId")
    Optional<ApplicationDraft> findOwnedForUpdate(@org.springframework.data.repository.query.Param("id") Long id,@org.springframework.data.repository.query.Param("userId") Long userId);

    List<ApplicationDraft> findByUserIdAndStatus(Long userId, String status);
}
