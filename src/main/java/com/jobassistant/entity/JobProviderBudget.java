package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
@Entity @Table(name="job_provider_budgets") @Getter @Setter @NoArgsConstructor
public class JobProviderBudget {
    @Id @Column(length=80) private String id;
    private long usedRequests;
    private long nextQuery;
    private Instant nextAllowedAt;
    public JobProviderBudget(String id){this.id=id;}
}
