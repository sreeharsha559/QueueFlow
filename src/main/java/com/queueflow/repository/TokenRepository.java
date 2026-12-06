package com.queueflow.repository;

import com.queueflow.entity.Counter;
import com.queueflow.entity.Organization;
import com.queueflow.entity.QueueService;
import com.queueflow.entity.Token;
import com.queueflow.entity.User;
import com.queueflow.enums.TokenStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TokenRepository extends JpaRepository<Token, Long> {

    Optional<Token> findByIdAndUser(Long id, User user);

    List<Token> findByUserOrderByCreatedAtDesc(User user);

    List<Token> findByUserAndStatusIn(User user, List<TokenStatus> statuses);

    List<Token> findByQueueServiceAndStatusOrderByCreatedAtAsc(QueueService service, TokenStatus status);

    List<Token> findByOrganizationAndStatusOrderByCreatedAtAsc(Organization organization, TokenStatus status);

    List<Token> findByCounterAndStatusOrderByCreatedAtAsc(Counter counter, TokenStatus status);

    List<Token> findByCounterAndStatusIn(Counter counter, List<TokenStatus> statuses);

    long countByQueueServiceAndStatus(QueueService service, TokenStatus status);

    long countByOrganizationAndStatus(Organization organization, TokenStatus status);

    long countByStatusAndCreatedAtAfter(TokenStatus status, LocalDateTime since);

    @Query("select count(t) from Token t where t.status = :status and t.createdAt >= :since")
    long countByStatusSince(@Param("status") TokenStatus status, @Param("since") LocalDateTime since);

    @Query("select count(t) from Token t where t.createdAt >= :since")
    long countCreatedSince(@Param("since") LocalDateTime since);

    @Query("select t.queueService.name, count(t) from Token t where t.createdAt >= :since group by t.queueService.name order by count(t) desc")
    List<Object[]> countByServiceSince(@Param("since") LocalDateTime since);

    @Query("select function('hour', t.createdAt), count(t) from Token t where t.createdAt >= :since group by function('hour', t.createdAt) order by function('hour', t.createdAt)")
    List<Object[]> countByHourSince(@Param("since") LocalDateTime since);

    /** Pessimistic lock used when staff picks the next token, to serialize concurrent calls. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Token t where t.queueService = :service and t.status = :status order by t.createdAt asc")
    List<Token> findWaitingForUpdate(@Param("service") QueueService service, @Param("status") TokenStatus status);

    boolean existsByUserAndQueueServiceAndStatusIn(User user, QueueService service, List<TokenStatus> statuses);

    List<Token> findByStatusAndCompletedAtAfter(TokenStatus status, LocalDateTime since);

    @Query("select function('date', t.createdAt), count(t) from Token t where t.createdAt >= :since group by function('date', t.createdAt) order by function('date', t.createdAt)")
    List<Object[]> countPerDaySince(@Param("since") LocalDateTime since);
}
