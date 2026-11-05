package com.jobassistant.repository;

import com.jobassistant.dto.JobSuggestionCandidate;
import com.jobassistant.entity.Job;
import com.jobassistant.enums.RemoteStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    Optional<Job> findBySourceAndSourceJobId(String source, String sourceJobId);
    Optional<Job> findByCanonicalPostingKey(String canonicalPostingKey);

    List<Job> findByIsActive(Boolean isActive);

    @Query(value="SELECT entries.source,COUNT(DISTINCT entries.job_id),MAX(entries.observed_at) FROM (SELECT o.source,o.job_id,o.last_seen_at AS observed_at FROM job_origins o JOIN jobs j ON j.id=o.job_id WHERE o.is_active=true AND j.is_active=true UNION ALL SELECT j.source,j.id AS job_id,j.last_seen_at AS observed_at FROM jobs j WHERE j.is_active=true AND NOT EXISTS(SELECT 1 FROM job_origins o WHERE o.job_id=j.id)) entries GROUP BY entries.source",nativeQuery=true)
    List<Object[]> sourceCatalogSummary();

    @Modifying(clearAutomatically=true,flushAutomatically=true)
    @Query("UPDATE Job j SET j.isActive=false, j.lastCheckedAt=:checked WHERE j.source=:source AND j.isActive=true AND LOCATE(CONCAT(:partition, ':'),j.sourceJobId)=1 AND (j.lastSeenAt IS NULL OR j.lastSeenAt<:checked) AND NOT EXISTS(SELECT o.id FROM JobOrigin o WHERE o.job=j)")
    int deactivatePartitionNotSeenSince(@Param("source") String source,@Param("partition") String partition,@Param("checked") java.time.LocalDateTime checked);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Job j
            SET j.isActive = false
            WHERE j.source = :source
              AND j.isActive = true
              AND (j.lastSeenAt IS NULL OR j.lastSeenAt < :refreshStartedAt)
              AND NOT EXISTS(SELECT o.id FROM JobOrigin o WHERE o.job=j)
            """)
    int deactivateNotSeenSince(
            @Param("source") String source,
            @Param("refreshStartedAt") java.time.LocalDateTime refreshStartedAt);
    @Modifying(clearAutomatically=true,flushAutomatically=true)
    @Query("UPDATE Job j SET j.isActive=false,j.lastCheckedAt=:checked WHERE j.isActive=true AND EXISTS(SELECT o.id FROM JobOrigin o WHERE o.job=j AND o.source=:source AND (:partition = '' OR LOCATE(CONCAT(:partition, ':'),o.sourceJobId)=1)) AND (NOT EXISTS(SELECT a.id FROM JobOrigin a WHERE a.job=j AND a.available=true) OR (EXISTS(SELECT auth.id FROM JobOrigin auth WHERE auth.job=j AND auth.authoritative=true) AND NOT EXISTS(SELECT live.id FROM JobOrigin live WHERE live.job=j AND live.authoritative=true AND live.available=true)))")
    int closeWithoutActiveOrigins(@Param("source")String source,@Param("partition")String partition,@Param("checked")java.time.LocalDateTime checked);

    @Query("""
            SELECT new com.jobassistant.dto.JobSuggestionCandidate(j.title, COUNT(j.id))
            FROM Job j
            WHERE j.isActive = true
              AND (j.deadline IS NULL OR j.deadline >= :today)
              AND (LOWER(j.title) LIKE :prefixPattern ESCAPE '\\'
                   OR LOWER(j.title) LIKE :wordPattern ESCAPE '\\')
            GROUP BY j.title
            ORDER BY COUNT(j.id) DESC, LOWER(j.title) ASC
            """)
    List<JobSuggestionCandidate> findTitleSuggestions(
            @Param("today") java.time.LocalDate today,
            @Param("prefixPattern") String prefixPattern,
            @Param("wordPattern") String wordPattern,
            Pageable pageable);

    @Query("""
            SELECT new com.jobassistant.dto.JobSuggestionCandidate(j.company, COUNT(j.id))
            FROM Job j
            WHERE j.isActive = true
              AND (j.deadline IS NULL OR j.deadline >= :today)
              AND (LOWER(j.company) LIKE :prefixPattern ESCAPE '\\'
                   OR LOWER(j.company) LIKE :wordPattern ESCAPE '\\')
            GROUP BY j.company
            ORDER BY COUNT(j.id) DESC, LOWER(j.company) ASC
            """)
    List<JobSuggestionCandidate> findCompanySuggestions(
            @Param("today") java.time.LocalDate today,
            @Param("prefixPattern") String prefixPattern,
            @Param("wordPattern") String wordPattern,
            Pageable pageable);

    @Query("""
            SELECT new com.jobassistant.dto.JobSuggestionCandidate(j.location, COUNT(j.id))
            FROM Job j
            WHERE j.isActive = true
              AND (j.deadline IS NULL OR j.deadline >= :today)
              AND (LOWER(j.location) LIKE :prefixPattern ESCAPE '\\'
                   OR LOWER(j.location) LIKE :wordPattern ESCAPE '\\')
            GROUP BY j.location
            ORDER BY COUNT(j.id) DESC, LOWER(j.location) ASC
            """)
    List<JobSuggestionCandidate> findLocationSuggestions(
            @Param("today") java.time.LocalDate today,
            @Param("prefixPattern") String prefixPattern,
            @Param("wordPattern") String wordPattern,
            Pageable pageable);

    @Query("""
            SELECT new com.jobassistant.dto.JobSuggestionCandidate(js.skill_name, COUNT(DISTINCT j.id))
            FROM JobSkill js
            JOIN js.job j
            WHERE j.isActive = true
              AND (j.deadline IS NULL OR j.deadline >= :today)
              AND (LOWER(js.skill_name) LIKE :prefixPattern ESCAPE '\\'
                   OR LOWER(js.skill_name) LIKE :wordPattern ESCAPE '\\')
            GROUP BY js.skill_name
            ORDER BY COUNT(DISTINCT j.id) DESC, LOWER(js.skill_name) ASC
            """)
    List<JobSuggestionCandidate> findSkillSuggestions(
            @Param("today") java.time.LocalDate today,
            @Param("prefixPattern") String prefixPattern,
            @Param("wordPattern") String wordPattern,
            Pageable pageable);
}
