package com.queueflow.repository;

import com.queueflow.entity.QueueService;
import com.queueflow.entity.TokenSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Optional;

public interface TokenSequenceRepository extends JpaRepository<TokenSequence, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TokenSequence s where s.queueService = :service and s.date = :date")
    Optional<TokenSequence> findForUpdate(@Param("service") QueueService service, @Param("date") LocalDate date);
}
