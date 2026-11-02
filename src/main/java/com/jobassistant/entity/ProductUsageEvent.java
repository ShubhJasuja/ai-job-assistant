package com.jobassistant.entity;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
@Entity @Table(name="product_usage_events",uniqueConstraints=@UniqueConstraint(columnNames={"user_id","kind","event_day"})) @Getter @Setter
public class ProductUsageEvent {
    @Id @Column(length=36) private String id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="user_id",nullable=false) @org.hibernate.annotations.OnDelete(action=org.hibernate.annotations.OnDeleteAction.CASCADE) private User user;
    @Column(nullable=false,length=30) private String kind;
    @Column(nullable=false) private LocalDate eventDay;
}
