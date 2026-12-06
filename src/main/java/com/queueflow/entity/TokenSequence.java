package com.queueflow.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

/**
 * Per-service daily sequence counter. Rows are locked with
 * PESSIMISTIC_WRITE inside the token-generation transaction so
 * concurrent requests cannot produce duplicate token numbers.
 */
@Entity
@Table(name = "token_sequences", uniqueConstraints = {
        @UniqueConstraint(name = "uq_token_seq_service_date", columnNames = {"queue_service_id", "sequence_date"})
})
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class TokenSequence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "queue_service_id", nullable = false)
    private QueueService queueService;

    @Column(name = "sequence_date", nullable = false)
    private LocalDate date;

    @Column(nullable = false)
    private int lastNumber = 0;

    @Version
    private Long version;
}
