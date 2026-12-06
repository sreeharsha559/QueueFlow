package com.queueflow.service;

import com.queueflow.entity.*;
import com.queueflow.enums.*;
import com.queueflow.exception.AppException;
import com.queueflow.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class TokenService {

    private static final List<TokenStatus> ACTIVE_STATUSES =
            List.of(TokenStatus.WAITING, TokenStatus.CALLED, TokenStatus.SERVING);

    private final TokenRepository tokenRepository;
    private final TokenSequenceRepository tokenSequenceRepository;
    private final QueueServiceRepository queueServiceRepository;
    private final CounterRepository counterRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final NotificationRepository notificationRepository;
    private final QueueEngine queueEngine;
    private final NotificationService notificationService;

    // ------------------------------------------------------------------
    // Token generation
    // ------------------------------------------------------------------

    @Transactional
    public Token generateToken(User user, Long serviceId, PriorityType priorityType) {
        // Lock the service row: serializes token-number allocation per service
        // and prevents duplicate sequence rows under concurrency.
        QueueService service = queueServiceRepository.findByIdForUpdate(serviceId)
                .orElseThrow(() -> new AppException("Service not found"));

        if (!service.isActive()) {
            throw new AppException("This service is currently unavailable.");
        }
        Organization org = service.getOrganization();
        if (org == null || !org.isActive()) {
            throw new AppException("This organization is currently unavailable.");
        }

        // Lock the user row so the same user cannot create two active tokens
        // for the same service concurrently (double-submit protection).
        User lockedUser = userRepository.findByIdForUpdate(user.getId())
                .orElseThrow(() -> new AppException("User not found"));

        if (tokenRepository.existsByUserAndQueueServiceAndStatusIn(
                lockedUser, service, ACTIVE_STATUSES)) {
            throw new AppException(
                    "You already have an active token for " + service.getName() + ".");
        }

        LocalDate today = LocalDate.now();
        TokenSequence sequence = tokenSequenceRepository
                .findForUpdate(service, today)
                .orElseGet(() -> TokenSequence.builder()
                        .queueService(service)
                        .date(today)
                        .lastNumber(0)
                        .build());
        sequence.setLastNumber(sequence.getLastNumber() + 1);
        tokenSequenceRepository.save(sequence);

        Token token = Token.builder()
                .tokenNumber(buildTokenNumber(service, sequence.getLastNumber()))
                .user(lockedUser)
                .queueService(service)
                .organization(org)
                .priorityType(priorityType == null ? PriorityType.NORMAL : priorityType)
                .status(TokenStatus.WAITING)
                .dailySequence(sequence.getLastNumber())
                .build();
        token = tokenRepository.save(token);

        recalculateQueue(service);
        notificationService.notify(lockedUser, token, "TOKEN_GENERATED",
                "Your token " + token.getTokenNumber() + " for "
                        + service.getName() + " has been generated.");
        return token;
    }

    private String buildTokenNumber(QueueService service, int seq) {
        String prefix = servicePrefix(service.getName());
        return prefix + String.format("%03d", seq);
    }

    /** First letter of the service name, uppercased (A-Z). */
    private String servicePrefix(String name) {
        if (name == null || name.isBlank()) return "X";
        char c = Character.toUpperCase(name.trim().charAt(0));
        return (c >= 'A' && c <= 'Z') ? String.valueOf(c) : "X";
    }

    // ------------------------------------------------------------------
    // User-facing queries
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Token> myActiveTokens(User user) {
        return tokenRepository.findByUserAndStatusIn(user, ACTIVE_STATUSES);
    }

    @Transactional(readOnly = true)
    public List<Token> myHistory(User user) {
        List<TokenStatus> done = List.of(TokenStatus.COMPLETED, TokenStatus.SKIPPED, TokenStatus.CANCELLED);
        return tokenRepository.findByUserOrderByCreatedAtDesc(user).stream()
                .filter(t -> done.contains(t.getStatus()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Token getOwnedToken(Long tokenId, User user) {
        return tokenRepository.findByIdAndUser(tokenId, user)
                .orElseThrow(() -> new AppException("Token not found"));
    }

    @Transactional
    public void cancelToken(User user, Long tokenId) {
        Token token = getOwnedToken(tokenId, user);
        if (token.getStatus() != TokenStatus.WAITING) {
            throw new AppException("Only waiting tokens can be cancelled.");
        }
        token.setStatus(TokenStatus.CANCELLED);
        tokenRepository.save(token);
        notificationService.notify(user, token, "TOKEN_CANCELLED",
                "Your token " + token.getTokenNumber() + " was cancelled.");
        recalculateQueue(token.getQueueService());
    }

    // ------------------------------------------------------------------
    // Queue recalculation (position + ETA for all waiting tokens)
    // ------------------------------------------------------------------

    @Transactional
    public void recalculateQueue(QueueService service) {
        List<Token> ordered = queueEngine.waitingForService(service);
        LocalDateTime now = LocalDateTime.now();

        for (int i = 0; i < ordered.size(); i++) {
            Token t = ordered.get(i);
            int pos = i + 1;
            Integer eta = queueEngine.estimateWaitMinutes(t, ordered, service, service.getOrganization());

            // notify once when a token reaches the front of the queue
            if (pos == 1) {
                notificationService.notify(t.getUser(), t, "POSITION_UPDATE",
                        "Your token " + t.getTokenNumber() + " is next in queue for "
                                + service.getName() + ". Please proceed to the counter.");
            }

            if (!Objects.equals(t.getQueuePosition(), pos)
                    || !Objects.equals(t.getEstimatedWaitTime(), eta)) {
                t.setQueuePosition(pos);
                t.setEstimatedWaitTime(eta);
                tokenRepository.save(t);
            }
        }
    }

    // ------------------------------------------------------------------
    // Staff operations
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<Counter> staffCounters(User staff) {
        return counterRepository.findByAssignedStaff(staff).stream()
                .filter(Counter::isActive).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> staffDashboardData(User staff) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Counter> counters = staffCounters(staff);
        data.put("counters", counters);
        if (!counters.isEmpty()) {
            Organization org = counters.get(0).getOrganization();
            data.put("organization", org);
            List<QueueService> services = queueServiceRepository
                    .findByOrganizationAndActiveTrue(org);
            data.put("services", services);
            Map<Long, List<Token>> queues = new LinkedHashMap<>();
            for (QueueService s : services) {
                queues.put(s.getId(), queueEngine.waitingForService(s));
            }
            data.put("queues", queues);
        }
        return data;
    }

    private Counter requireStaffCounter(User staff, Long counterId) {
        Counter counter = counterRepository.findById(counterId)
                .orElseThrow(() -> new AppException("Counter not found"));
        if (!counter.isActive()) {
            throw new AppException("Counter is inactive.");
        }
        boolean isAdmin = staff.getRole() == Role.ADMIN;
        if (!isAdmin && (counter.getAssignedStaff() == null
                || !counter.getAssignedStaff().getId().equals(staff.getId()))) {
            throw new AppException("You are not assigned to this counter.");
        }
        return counter;
    }

    private void requireCounterFree(Counter counter) {
        if (counter.getStatus() == CounterStatus.BUSY) {
            throw new AppException("Counter is currently serving a token. Complete or skip it first.");
        }
        if (counter.getStatus() == CounterStatus.OFFLINE) {
            throw new AppException("Counter is offline.");
        }
    }

    @Transactional
    public Token callNext(User staff, Long counterId, Long serviceId) {
        Counter counter = requireStaffCounter(staff, counterId);
        requireCounterFree(counter);
        QueueService service = queueServiceRepository.findById(serviceId)
                .orElseThrow(() -> new AppException("Service not found"));
        if (!service.getOrganization().getId().equals(counter.getOrganization().getId())) {
            throw new AppException("Service does not belong to this counter's organization.");
        }
        Token next = queueEngine.nextForService(service);
        if (next == null) {
            throw new AppException("No waiting tokens for " + service.getName() + ".");
        }
        return transitionToCalled(next, counter);
    }

    @Transactional
    public Token callSpecific(User staff, Long tokenId, Long counterId) {
        Counter counter = requireStaffCounter(staff, counterId);
        requireCounterFree(counter);
        Token token = tokenRepository.findById(tokenId)
                .orElseThrow(() -> new AppException("Token not found"));
        if (token.getStatus() != TokenStatus.WAITING) {
            throw new AppException("Only waiting tokens can be called.");
        }
        if (!token.getOrganization().getId().equals(counter.getOrganization().getId())) {
            throw new AppException("Token does not belong to this counter's organization.");
        }
        return transitionToCalled(token, counter);
    }

    private Token transitionToCalled(Token token, Counter counter) {
        token.setStatus(TokenStatus.CALLED);
        token.setCalledAt(LocalDateTime.now());
        token.setCounter(counter);
        tokenRepository.save(token);
        counter.setStatus(CounterStatus.BUSY);
        counterRepository.save(counter);
        recalculateQueue(token.getQueueService());
        notificationService.notify(token.getUser(), token, "TOKEN_CALLED",
                "Token " + token.getTokenNumber() + " has been called. Please proceed to counter "
                        + counter.getCounterNumber() + ".");
        return token;
    }

    @Transactional
    public Token startService(User staff, Long tokenId) {
        Token token = tokenRepository.findById(tokenId)
                .orElseThrow(() -> new AppException("Token not found"));
        requireStaffForToken(staff, token);
        if (token.getStatus() != TokenStatus.CALLED) {
            throw new AppException("Only called tokens can be started.");
        }
        token.setStatus(TokenStatus.SERVING);
        token.setServingAt(LocalDateTime.now());
        tokenRepository.save(token);
        notificationService.notify(token.getUser(), token, "TOKEN_SERVING",
                "Service has started for token " + token.getTokenNumber() + ".");
        return token;
    }

    @Transactional
    public Token completeService(User staff, Long tokenId) {
        Token token = tokenRepository.findById(tokenId)
                .orElseThrow(() -> new AppException("Token not found"));
        requireStaffForToken(staff, token);
        if (token.getStatus() != TokenStatus.SERVING) {
            throw new AppException("Only serving tokens can be completed.");
        }
        token.setStatus(TokenStatus.COMPLETED);
        token.setCompletedAt(LocalDateTime.now());
        tokenRepository.save(token);
        releaseCounterIfIdle(token.getCounter());
        notificationService.notify(token.getUser(), token, "TOKEN_COMPLETED",
                "Service completed for token " + token.getTokenNumber() + ". Thank you!");
        recalculateQueue(token.getQueueService());
        return token;
    }

    @Transactional
    public Token skipToken(User staff, Long tokenId) {
        Token token = tokenRepository.findById(tokenId)
                .orElseThrow(() -> new AppException("Token not found"));
        if (token.getStatus() != TokenStatus.WAITING && token.getStatus() != TokenStatus.CALLED) {
            throw new AppException("Only waiting or called tokens can be skipped.");
        }
        requireStaffForToken(staff, token);
        Counter oldCounter = token.getCounter();
        token.setStatus(TokenStatus.SKIPPED);
        token.setCompletedAt(LocalDateTime.now());
        tokenRepository.save(token);
        releaseCounterIfIdle(oldCounter);
        notificationService.notify(token.getUser(), token, "TOKEN_SKIPPED",
                "Token " + token.getTokenNumber() + " was skipped.");
        recalculateQueue(token.getQueueService());
        return token;
    }

    /** Staff must be assigned to a counter in the token's organization (or be admin). */
    private void requireStaffForToken(User staff, Token token) {
        if (staff.getRole() == Role.ADMIN) return;
        Long orgId = token.getOrganization().getId();
        boolean allowed = staffCounters(staff).stream()
                .anyMatch(c -> c.getOrganization().getId().equals(orgId));
        if (!allowed) {
            throw new AppException("You are not authorized for this queue.");
        }
    }

    private void releaseCounterIfIdle(Counter counter) {
        if (counter == null) return;
        boolean busy = tokenRepository.findByCounterAndStatusOrderByCreatedAtAsc(
                counter, TokenStatus.SERVING).size()
                + tokenRepository.findByCounterAndStatusOrderByCreatedAtAsc(
                counter, TokenStatus.CALLED).size() > 0;
        if (!busy) {
            counter.setStatus(CounterStatus.AVAILABLE);
            counterRepository.save(counter);
        }
    }

    @Transactional
    public Counter setCounterStatus(User staff, Long counterId, CounterStatus status) {
        Counter counter = requireStaffCounter(staff, counterId);
        if (status == CounterStatus.BUSY) {
            throw new AppException("Counter status cannot be set to BUSY manually.");
        }
        if (counter.getStatus() == CounterStatus.BUSY
                && (tokenRepository.findByCounterAndStatusOrderByCreatedAtAsc(counter, TokenStatus.SERVING).size()
                + tokenRepository.findByCounterAndStatusOrderByCreatedAtAsc(counter, TokenStatus.CALLED).size()) > 0) {
            throw new AppException("Cannot change status while serving a token.");
        }
        counter.setStatus(status);
        return counterRepository.save(counter);
    }

    // ------------------------------------------------------------------
    // JSON views for polling endpoints / API
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Map<String, Object> tokenView(Token token) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", token.getId());
        v.put("tokenNumber", token.getTokenNumber());
        v.put("serviceId", token.getQueueService().getId());
        v.put("serviceName", token.getQueueService().getName());
        v.put("organizationName", token.getOrganization().getName());
        v.put("priority", token.getPriorityType().name());
        v.put("status", token.getStatus().name());
        v.put("createdAt", token.getCreatedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        v.put("calledAt", token.getCalledAt() == null ? null : token.getCalledAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        v.put("completedAt", token.getCompletedAt() == null ? null : token.getCompletedAt().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        v.put("counterNumber", token.getCounter() == null ? null : token.getCounter().getCounterNumber());

        if (token.getStatus() == TokenStatus.WAITING) {
            List<Token> ordered = queueEngine.waitingForService(token.getQueueService());
            v.put("queuePosition", queueEngine.positionOf(token, ordered));
            v.put("peopleAhead", queueEngine.peopleAhead(token, ordered));
            v.put("etaMinutes", queueEngine.estimateWaitMinutes(
                    token, ordered, token.getQueueService(), token.getOrganization()));
        } else {
            v.put("queuePosition", token.getQueuePosition());
            v.put("peopleAhead", null);
            v.put("etaMinutes", token.getStatus() == TokenStatus.SERVING
                    || token.getStatus() == TokenStatus.CALLED ? 0 : null);
        }
        return v;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> activeTokenViews(User user) {
        List<Token> tokens = myActiveTokens(user);
        List<Map<String, Object>> views = new ArrayList<>();
        for (Token t : tokens) views.add(tokenView(t));
        return views;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> queueViewForService(Long serviceId) {
        QueueService service = queueServiceRepository.findById(serviceId)
                .orElseThrow(() -> new AppException("Service not found"));
        List<Token> ordered = queueEngine.waitingForService(service);
        List<Map<String, Object>> views = new ArrayList<>();
        for (Token t : ordered) {
            Map<String, Object> v = tokenView(t);
            v.put("userName", t.getUser().getFullName());
            views.add(v);
        }
        return views;
    }
}
