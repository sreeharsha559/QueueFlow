package com.queueflow.service;

import com.queueflow.entity.User;
import com.queueflow.enums.Role;
import com.queueflow.enums.TokenStatus;
import com.queueflow.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final QueueServiceRepository queueServiceRepository;
    private final CounterRepository counterRepository;
    private final TokenRepository tokenRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> dashboardStats() {
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalUsers", userRepository.count());
        stats.put("activeUsers", userRepository.countByActiveTrue());
        stats.put("totalOrganizations", organizationRepository.count());
        stats.put("activeServices", queueServiceRepository.countByActiveTrue());
        stats.put("totalCounters", counterRepository.count());
        stats.put("availableCounters", counterRepository.findAll().stream()
                .filter(c -> c.isActive() && c.getStatus() == com.queueflow.enums.CounterStatus.AVAILABLE).count());
        stats.put("tokensToday", tokenRepository.countCreatedSince(startOfDay));
        stats.put("completedToday", tokenRepository.countByStatusSince(TokenStatus.COMPLETED, startOfDay));
        stats.put("waitingNow", tokenRepository.countByStatusSince(TokenStatus.WAITING, LocalDateTime.of(2000,1,1,0,0)));
        stats.put("skippedToday", tokenRepository.countByStatusSince(TokenStatus.SKIPPED, startOfDay));

        // average waiting time today (createdAt -> completedAt) in minutes
        List<com.queueflow.entity.Token> completed =
                tokenRepository.findByStatusAndCompletedAtAfter(TokenStatus.COMPLETED, startOfDay);
        double avg = completed.stream()
                .mapToLong(t -> java.time.Duration.between(t.getCreatedAt(), t.getCompletedAt()).toMinutes())
                .average().orElse(0.0);
        stats.put("avgWaitMinutesToday", Math.round(avg * 10.0) / 10.0);

        // tokens per day (last 7 days)
        Map<String, Long> perDay = new TreeMap<>();
        for (int i = 6; i >= 0; i--) {
            perDay.put(LocalDate.now().minusDays(i).toString(), 0L);
        }
        tokenRepository.countPerDaySince(weekAgo).forEach(row -> {
            String key = row[0].toString();
            perDay.merge(key.length() > 10 ? key.substring(0, 10) : key, (Long) row[1], Long::sum);
        });
        stats.put("tokensPerDay", perDay);

        // tokens by service (last 7 days)
        Map<String, Long> byService = new LinkedHashMap<>();
        tokenRepository.countByServiceSince(weekAgo).forEach(row ->
                byService.put((String) row[0], (Long) row[1]));
        stats.put("tokensByService", byService);

        // completion rate today
        long totalToday = tokenRepository.countCreatedSince(startOfDay);
        long doneToday = tokenRepository.countByStatusSince(TokenStatus.COMPLETED, startOfDay);
        stats.put("completionRate", totalToday == 0 ? 0 : Math.round(doneToday * 100.0 / totalToday));

        // tokens per hour today (peak hours)
        Map<Integer, Long> byHour = new TreeMap<>();
        tokenRepository.countByHourSince(startOfDay).forEach(row ->
                byHour.put(((Number) row[0]).intValue(), (Long) row[1]));
        stats.put("tokensByHour", byHour);

        // per-organization queue snapshot
        List<Map<String, Object>> orgQueues = new ArrayList<>();
        organizationRepository.findAll().forEach(org -> {
            Map<String, Object> oq = new LinkedHashMap<>();
            oq.put("name", org.getName());
            oq.put("waiting", tokenRepository.countByOrganizationAndStatus(org, TokenStatus.WAITING));
            oq.put("serving", tokenRepository.countByOrganizationAndStatus(org, TokenStatus.SERVING));
            oq.put("counters", counterRepository.countByOrganizationAndStatusAndActiveTrue(
                    org, com.queueflow.enums.CounterStatus.AVAILABLE));
            orgQueues.add(oq);
        });
        stats.put("orgQueues", orgQueues);

        return stats;
    }
}
