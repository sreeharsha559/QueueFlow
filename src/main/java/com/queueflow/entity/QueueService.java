package com.queueflow.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.*;

@Entity
@Table(name = "queue_services", indexes = {
        @Index(name = "idx_qs_org", columnList = "organization_id")
})
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class QueueService {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 1000)
    private String description;

    /** Average minutes a counter spends per token. */
    @Positive
    @Column(nullable = false)
    private int averageServiceTime = 10;

    @Column(nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;
}
