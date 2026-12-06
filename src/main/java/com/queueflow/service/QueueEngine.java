package com.queueflow.service;

import com.queueflow.entity.Counter;
import com.queueflow.entity.Organization;
import com.queueflow.entity.QueueService;
import com.queueflow.entity.Token;
import com.queueflow.enums.PriorityType;
import com.queueflow.enums.TokenStatus;
import com.queueflow.repository.CounterRepository;
import com.queueflow.repository.TokenRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Central queue scheduling logic.
 *
 * Scheduling policy (documented):
 *  1. Only tokens with status WAITING are eligible.
 *  2. Base priority order: EMERGENCY > DISABLED > ELDERLY > NORMAL.
 *  3. FIFO (createdAt ascending) inside each priority level.
 *  4. Fairness / aging: a NORMAL/ELDERLY/DISABLED token that has been
 *     waiting longer than AGING_THRESHOLD_MINUTES is promoted one
 *     priority level so regular users are not starved by a continuous
 *     stream of higher-priority arrivals.
 */
@Component
@RequiredArgsConstructor
public class QueueEngine {

    /** Minutes a token may wait before being promoted one priority level. */
    public static final long AGING_THRESHOLD_MINUTES = 30;

    private final TokenRepository tokenRepository;
    private final CounterRepository counterRepository;

    /** Rank used for ordering: lower = served sooner. */
    public int effectiveRank(Token token, LocalDateTime now) {
        int rank = switch (token.getPriorityType()) {
            case EMERGENCY -> 0;
            case DISABLED -> 1;
            case ELDERLY -> 2;
            case NORMAL -> 3;
        };
        if (Duration.between(token.getCreatedAt(), now).toMinutes() >= AGING_THRESHOLD_MINUTES
                && rank > 0) {
            rank--; // aged one level
        }
        return rank;
    }

    /**
     * Orders eligible waiting tokens for a queue (service-level or org-level)
     * according to the scheduling policy above.
     */
    public List<Token> orderWaiting(List<Token> waiting, LocalDateTime now) {
        List<Token> ordered = new ArrayList<>(waiting);
        ordered.sort(Comparator
                .comparingInt((Token t) -> effectiveRank(t, now))
                .thenComparing(Token::getCreatedAt)
                .thenComparing(Token::getId));
        return ordered;
    }

    /** 1-based position of the token inside the ordered waiting list. */
    public int positionOf(Token token, List<Token> orderedWaiting) {
        for (int i = 0; i < orderedWaiting.size(); i++) {
            if (orderedWaiting.get(i).getId().equals(token.getId())) {
                return i + 1;
            }
        }
        return -1;
    }

    /** Number of eligible waiting tokens ahead of the given token. */
    public int peopleAhead(Token token, List<Token> orderedWaiting) {
        int pos = positionOf(token, orderedWaiting);
        return pos > 0 ? pos - 1 : 0;
    }

    /**
     * Estimated waiting time in minutes:
     *   peopleAhead * averageServiceTime / activeCounters
     * Returns null when there are no active counters to serve the queue.
     */
    public Integer estimateWaitMinutes(Token token, List<Token> orderedWaiting,
                                       QueueService service, Organization organization) {
        int ahead = peopleAhead(token, orderedWaiting);
        long activeCounters = counterRepository
                .findByOrganizationAndActiveTrue(organization).stream()
                .filter(c -> c.getStatus() != com.queueflow.enums.CounterStatus.OFFLINE)
                .count();
        if (activeCounters == 0) {
            return null;
        }
        double minutes = (double) ahead * service.getAverageServiceTime() / activeCounters;
        return (int) Math.ceil(minutes);
    }

    /** Ordered waiting tokens for one service. */
    public List<Token> waitingForService(QueueService service) {
        List<Token> waiting = tokenRepository
                .findByQueueServiceAndStatusOrderByCreatedAtAsc(service, TokenStatus.WAITING);
        return orderWaiting(waiting, LocalDateTime.now());
    }

    /** Ordered waiting tokens across an entire organization. */
    public List<Token> waitingForOrganization(Organization organization) {
        List<Token> waiting = tokenRepository
                .findByOrganizationAndStatusOrderByCreatedAtAsc(organization, TokenStatus.WAITING);
        return orderWaiting(waiting, LocalDateTime.now());
    }

    /** Next token that should be called for the given service queue. */
    public Token nextForService(QueueService service) {
        List<Token> ordered = waitingForService(service);
        return ordered.isEmpty() ? null : ordered.get(0);
    }
}
