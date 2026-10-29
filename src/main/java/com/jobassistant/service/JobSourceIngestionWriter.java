package com.jobassistant.service;

import com.jobassistant.dto.JobSourceRefreshSummary;
import com.jobassistant.entity.Job;
import com.jobassistant.entity.JobSkill;
import com.jobassistant.repository.JobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.time.LocalDateTime;

@Service
public class JobSourceIngestionWriter {
    private static final Logger logger = LoggerFactory.getLogger(JobSourceIngestionWriter.class);

    private final JobRepository repository;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;
    private com.jobassistant.repository.JobOriginRepository origins;
    private CompensationTaskStore compensation;
    private JobIngestionLeaseStore leases;
    @org.springframework.beans.factory.annotation.Autowired public void configureLeases(JobIngestionLeaseStore leases){this.leases=leases;}
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    public void configureCompensation(CompensationTaskStore compensation){this.compensation=compensation;}
    @org.springframework.beans.factory.annotation.Autowired
    public void configureOrigins(com.jobassistant.repository.JobOriginRepository origins){this.origins=origins;}

    public JobSourceIngestionWriter(JobRepository repository) {
        this.repository = repository;
    }

    @Transactional(timeout=30)
    public JobSourceRefreshSummary persistFenced(JobIngestionLeaseStore.Lease lease,List<Job> jobs){
        if(jobs.size()>200)throw new IllegalArgumentException("Inventory batches are limited to 200 listings.");
        leases.fence(lease);var result=persist(lease.source(),jobs);leases.progress(lease,result);return result;
    }
    @Transactional(timeout=30)
    public int reconcileFenced(JobIngestionLeaseStore.Lease lease,java.util.Set<String> partitions,LocalDateTime cutoff,boolean all){
        leases.fence(lease);if(all)return deactivateNotSeenSince(lease.source(),cutoff);
        int closed=0;for(String partition:partitions)closed+=deactivatePartitionNotSeenSince(lease.source(),partition,cutoff);return closed;
    }

    @Transactional
    public JobSourceRefreshSummary persist(String sourceName, List<Job> fetched) {
        int added = 0;
        int updated = 0;
        int skipped = 0;
        int observed = 0;
        List<Job> payTasks=new java.util.ArrayList<>();
        LocalDateTime observedAt = LocalDateTime.now();
        for (Job job : fetched) {
            if (job == null || job.getTitle() == null || job.getTitle().isBlank()
                    || job.getCompany() == null || job.getCompany().isBlank()
                    || job.getSourceJobId() == null || job.getSourceJobId().isBlank()
                    ||job.getTitle().length()>512||job.getCompany().length()>255||job.getSourceJobId().length()>255
                    ||tooLong(job.getLocation(),4000)||tooLong(job.getApplicationUrl(),1024)||tooLong(job.getEmploymentType(),50)||tooLong(job.getSalaryDisplay(),1000)) {
                logger.warn("Skipping incomplete job from source {}", sourceName);
                skipped++;
                continue;
            }
            if (job.getSource() != null && !job.getSource().isBlank()
                    && !sourceName.equals(job.getSource())) {
                logger.warn("Skipping job whose source does not match refresh source {}", sourceName);
                skipped++;
                continue;
            }
            String source = sourceName;
            if(job.getLocation()==null||job.getLocation().isBlank())job.setLocation("Location unspecified");
            JobText.normalizeMetadata(job);
            job.setSource(source);
            job.setLastSeenAt(observedAt);
            job.setLastCheckedAt(observedAt);
            var origin=origins==null?null:origins.findBySourceAndSourceJobId(source,job.getSourceJobId()).orElse(null);
            Job existing = origin==null?repository.findBySourceAndSourceJobId(source, job.getSourceJobId()).orElse(null):origin.getJob();
            String key=CanonicalPostingKey.of(job.getApplicationUrl());
            if(existing==null&&key!=null)existing=repository.findByCanonicalPostingKey(key).orElse(null);
            // Serialize with the salary worker before reading retained pay. Refresh avoids writing an old
            // Hibernate snapshot over compensation saved while this inventory transaction was fetching rows.
            // PostgreSQL NO KEY UPDATE permits candidate FK inserts while the inventory transaction runs.
            if(existing!=null&&entityManager!=null&&"greenhouse".equals(existing.getSource())){
                var dialect=entityManager.unwrap(org.hibernate.Session.class).getSessionFactory().unwrap(org.hibernate.engine.spi.SessionFactoryImplementor.class).getJdbcServices().getDialect();
                if(dialect instanceof org.hibernate.dialect.PostgreSQLDialect)
                    entityManager.createNativeQuery("SELECT id FROM jobs WHERE id=:id FOR NO KEY UPDATE").setParameter("id",existing.getId()).getSingleResult();
                else entityManager.lock(existing,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
                entityManager.refresh(existing);
            }
            if (existing == null) {
                job.setCanonicalPostingKey(key);
                existing=repository.save(job);
                added++;
            } else {
                boolean authoritative=java.util.Set.of("greenhouse","lever","ashby").contains(source);
                boolean promote=authoritative&&!java.util.Set.of("greenhouse","lever","ashby").contains(existing.getSource());
                boolean primary=promote||source.equals(existing.getSource())&&job.getSourceJobId().equals(existing.getSourceJobId());
                boolean changed=primary?changed(existing,job):origin==null||!origin.isAvailable()||!Boolean.TRUE.equals(existing.getIsActive());
                if(primary){updateExisting(existing, job, observedAt);existing.setCanonicalPostingKey(key);if(promote){existing.setSource(source);existing.setSourceJobId(job.getSourceJobId());}}
                else{existing.setLastSeenAt(observedAt);existing.setLastCheckedAt(observedAt);if(authoritative||existing.getOrigins().stream().noneMatch(com.jobassistant.entity.JobOrigin::isAuthoritative))existing.setIsActive(true);}
                existing=repository.save(existing);
                if(changed)updated++;
            }
            if(origins!=null){
                if(origin==null){origin=new com.jobassistant.entity.JobOrigin();origin.setJob(existing);origin.setSource(source);origin.setSourceJobId(job.getSourceJobId());origin.setFirstSeenAt(observedAt);existing.getOrigins().add(origin);}
                origin.setAuthoritative(java.util.Set.of("greenhouse","lever","ashby").contains(source));
                origin.setAvailable(true);origin.setLastSeenAt(observedAt);origin.setApplicationUrl(job.getApplicationUrl());origins.save(origin);
            }
            if(compensation!=null&&"greenhouse".equals(existing.getSource())&&existing.getSalaryDisplay()==null)payTasks.add(existing);
            // Bound Hibernate dirty checking during the following origin lookup; retain one atomic refresh transaction.
            if(entityManager!=null&&++observed%100==0){entityManager.flush();if(compensation!=null)payTasks.forEach(compensation::enqueue);payTasks.clear();entityManager.clear();}
        }
        if(compensation!=null&&!payTasks.isEmpty()){repository.flush();payTasks.forEach(compensation::enqueue);}
        logger.info("Job source {} refresh complete: fetched={}, added={}, updated={}, skipped={}",
                sourceName, fetched.size(), added, updated, skipped);
        return new JobSourceRefreshSummary(sourceName, fetched.size(), added, updated, skipped, skipped == 0);
    }

    @Transactional
    public int deactivateNotSeenSince(String sourceName, java.time.LocalDateTime refreshStartedAt) {
        int closed=0;if(origins!=null){origins.closeMissing(sourceName,"",refreshStartedAt);closed=repository.closeWithoutActiveOrigins(sourceName,"",refreshStartedAt);}
        return closed+repository.deactivateNotSeenSince(sourceName, refreshStartedAt);
    }
    @Transactional
    public int deactivatePartitionNotSeenSince(String source,String partition,LocalDateTime checked) {
        int closed=0;if(origins!=null){origins.closeMissing(source,partition,checked);closed=repository.closeWithoutActiveOrigins(source,partition,checked);}
        return closed+repository.deactivatePartitionNotSeenSince(source,partition,checked);
    }

    private void updateExisting(Job existing, Job incoming, LocalDateTime observedAt) {
        if(incoming.getSalaryDisplay()!=null||!java.util.Objects.equals(existing.getSourceUpdatedAt(),incoming.getSourceUpdatedAt())
                ||!java.util.Objects.equals(existing.getDescription(),incoming.getDescription()))existing.setCompensationCheckedAt(null);
        existing.setTitle(incoming.getTitle());
        existing.setCompany(incoming.getCompany());
        existing.setLocation(incoming.getLocation());
        existing.setRemoteStatus(incoming.getRemoteStatus());
        existing.setEmploymentType(incoming.getEmploymentType());
        existing.setCountryCode(incoming.getCountryCode());existing.setDescriptionSnippet(incoming.isDescriptionSnippet());
        if(!"greenhouse".equals(incoming.getSource())||incoming.isCompensationChecked()||incoming.getSalaryDisplay()!=null
                ||!java.util.Objects.equals(existing.getSourceUpdatedAt(),incoming.getSourceUpdatedAt())
                ||!java.util.Objects.equals(existing.getDescription(),incoming.getDescription())
                ||java.util.Objects.equals(existing.getSalaryDisplay(),JobCompensation.description(existing.getDescription())))
            existing.setSalaryDisplay(incoming.getSalaryDisplay());
        existing.setExperienceLevel(incoming.getExperienceLevel());
        existing.setLastCheckedAt(observedAt);
        existing.setDescription(incoming.getDescription());
        existing.setApplicationUrl(incoming.getApplicationUrl());
        existing.setPostedDate(incoming.getPostedDate());
        existing.setPublishedAt(incoming.getPublishedAt());
        existing.setSourceCreatedAt(incoming.getSourceCreatedAt());
        existing.setPublicationBasis(incoming.getPublicationBasis());
        existing.setSourceUpdatedAt(incoming.getSourceUpdatedAt());
        existing.setLastSeenAt(observedAt);
        existing.setIsActive(true);
        var existingSkills=existing.getJobSkills().stream().map(JobSkill::getSkill_name).collect(java.util.stream.Collectors.toSet());
        var incomingSkills=incoming.getJobSkills().stream().map(JobSkill::getSkill_name).collect(java.util.stream.Collectors.toSet());
        if(!existingSkills.equals(incomingSkills)) {
            existing.getJobSkills().clear();
            for (JobSkill skill : incoming.getJobSkills()) {
                existing.getJobSkills().add(JobSkill.builder()
                        .job(existing)
                        .skill_name(skill.getSkill_name())
                        .build());
            }
        }
    }
    private boolean changed(Job a,Job b) {
        return !java.util.Objects.equals(a.getPublishedAt(),b.getPublishedAt())||!java.util.Objects.equals(a.getSourceCreatedAt(),b.getSourceCreatedAt())||!java.util.Objects.equals(a.getPublicationBasis(),b.getPublicationBasis())
            ||!java.util.Objects.equals(a.getTitle(),b.getTitle())||!java.util.Objects.equals(a.getCompany(),b.getCompany())
            ||!java.util.Objects.equals(a.getLocation(),b.getLocation())||a.getRemoteStatus()!=b.getRemoteStatus()
            ||!java.util.Objects.equals(a.getEmploymentType(),b.getEmploymentType())||!java.util.Objects.equals(a.getDescription(),b.getDescription())
            ||!java.util.Objects.equals(a.getApplicationUrl(),b.getApplicationUrl())||!java.util.Objects.equals(a.getPostedDate(),b.getPostedDate())
            ||!java.util.Objects.equals(a.getSalaryDisplay(),b.getSalaryDisplay())||!java.util.Objects.equals(a.getExperienceLevel(),b.getExperienceLevel())||!java.util.Objects.equals(a.getCountryCode(),b.getCountryCode())||a.isDescriptionSnippet()!=b.isDescriptionSnippet()
            ||!Boolean.TRUE.equals(a.getIsActive())||!a.getJobSkills().stream().map(JobSkill::getSkill_name).collect(java.util.stream.Collectors.toSet()).equals(b.getJobSkills().stream().map(JobSkill::getSkill_name).collect(java.util.stream.Collectors.toSet()));
    }
    private static boolean tooLong(String value,int maximum){return value!=null&&value.length()>maximum;}
}
