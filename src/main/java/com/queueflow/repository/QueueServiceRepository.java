package com.queueflow.repository;

import com.queueflow.entity.Organization;
import com.queueflow.entity.QueueService;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QueueServiceRepository extends JpaRepository<QueueService, Long> {

    /** Pessimistic lock — serializes token-number allocation per service. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from QueueService s where s.id = :id")
    Optional<QueueService> findByIdForUpdate(@Param("id") Long id);
    List<QueueService> findByOrganizationAndActiveTrue(Organization organization);
    List<QueueService> findByOrganization(Organization organization);
    List<QueueService> findByActiveTrue();
    long countByActiveTrue();
}
