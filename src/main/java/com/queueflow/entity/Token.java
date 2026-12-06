package com.queueflow.entity;

import com.queueflow.enums.PriorityType;
import com.queueflow.enums.TokenStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "tokens", indexes = {
        @Index(name = "idx_tokens_user", columnList = "user_id"),
        @Index(name = "idx_tokens_service_status", columnList = "queue_service_id, status"),
        @Index(name = "idx_tokens_counter_status", columnList = "counter_id, status"),
        @Index(name = "idx_tokens_org_status", columnList = "organization_id, status")
})
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Token {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** e.g. A001 — unique per queue service. */
    @Column(nullable = false, length = 20)
    private String tokenNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "queue_service_id", nullable = false)
    private QueueService queueService;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    /** Counter the token was called/served at; null while purely waiting. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "counter_id")
    private Counter counter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PriorityType priorityType = PriorityType.NORMAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TokenStatus status = TokenStatus.WAITING;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime calledAt;
    private LocalDateTime servingAt;
    private LocalDateTime completedAt;

    /** Estimated waiting time in minutes at last calculation. */
    private Integer estimatedWaitTime;

    /** Queue position at last calculation (1 = next). */
    private Integer queuePosition;

    /** 1-based daily sequence used to build tokenNumber. */
    @Column(nullable = false)
    private int dailySequence;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
