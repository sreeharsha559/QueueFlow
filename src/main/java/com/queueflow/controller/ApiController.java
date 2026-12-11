package com.queueflow.controller;

import com.queueflow.dto.ApiResponse;
import com.queueflow.dto.TokenGenerateRequest;
import com.queueflow.entity.*;
import com.queueflow.enums.*;
import com.queueflow.exception.AppException;
import com.queueflow.repository.NotificationRepository;
import com.queueflow.repository.TokenRepository;
import com.queueflow.repository.UserRepository;
import com.queueflow.service.*;
import com.queueflow.util.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * REST-style JSON endpoints used by JavaScript polling.
 * All data comes from MySQL — the database is the single source of truth.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ApiController {

    private final CurrentUser currentUser;
    private final TokenService tokenService;
    private final QueueServiceService queueServiceService;
    private final NotificationService notificationService;
    private final NotificationRepository notificationRepository;
    private final TokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final AnalyticsService analyticsService;

    // ---------------- User endpoints ----------------

    /** Active tokens (WAITING/CALLED/SERVING) for the logged-in user. */
    @GetMapping("/tokens/my/active")
    public ResponseEntity<?> myActiveTokens() {
        User user = requireUser();
        return ResponseEntity.ok(ApiResponse.ok("ok", tokenService.activeTokenViews(user)));
    }

    /** Token history for the logged-in user. */
    @GetMapping("/tokens/my/history")
    public ResponseEntity<?> myHistory() {
        User user = requireUser();
        List<Map<String, Object>> views = tokenService.myHistory(user).stream()
                .map(tokenService::tokenView).toList();
        return ResponseEntity.ok(ApiResponse.ok("ok", views));
    }

    /** Position/ETA for a single token — ownership enforced. */
    @GetMapping("/tokens/{tokenId}/position")
    public ResponseEntity<?> tokenPosition(@PathVariable Long tokenId) {
        User user = requireUser();
        Token token = tokenService.getOwnedToken(tokenId, user);
        return ResponseEntity.ok(ApiResponse.ok("ok", tokenService.tokenView(token)));
    }

    /** Generate a token (JSON). Duplicate submissions are rejected. */
    @PostMapping("/tokens/generate")
    public ResponseEntity<?> generateToken(@Valid @RequestBody TokenGenerateRequest request) {
        User user = requireUser();
        Token token = tokenService.generateToken(user, request.serviceId(), request.priorityType());
        return ResponseEntity.ok(ApiResponse.ok(
                "Token " + token.getTokenNumber() + " generated.",
                tokenService.tokenView(token)));
    }

    /** Cancel own waiting token. */
    @PostMapping("/tokens/{tokenId}/cancel")
    public ResponseEntity<?> cancelToken(@PathVariable Long tokenId) {
        User user = requireUser();
        tokenService.cancelToken(user, tokenId);
        return ResponseEntity.ok(ApiResponse.ok("Token cancelled."));
    }

    /** Ordered waiting queue for a service (used by user "view queue" too). */
    @GetMapping("/queue/service/{serviceId}")
    public ResponseEntity<?> queueForService(@PathVariable Long serviceId) {
        requireUser();
        return ResponseEntity.ok(ApiResponse.ok("ok",
                tokenService.queueViewForService(serviceId)));
    }

    // ---------------- Notification endpoints ----------------

    @GetMapping("/notifications/unread-count")
    public ResponseEntity<?> unreadCount() {
        User user = requireUser();
        return ResponseEntity.ok(Map.of("count", notificationService.unreadCount(user)));
    }

    @GetMapping("/notifications/recent")
    public ResponseEntity<?> recentNotifications() {
        User user = requireUser();
        List<Map<String, Object>> views = notificationService.recentFor(user, 10).stream()
                .map(this::notificationView).toList();
        return ResponseEntity.ok(ApiResponse.ok("ok", views));
    }

    @PostMapping("/notifications/{id}/read")
    public ResponseEntity<?> markRead(@PathVariable Long id) {
        User user = requireUser();
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> new AppException("Notification not found"));
        notificationService.markRead(n, user);
        return ResponseEntity.ok(ApiResponse.ok("Marked as read."));
    }

    @PostMapping("/notifications/read-all")
    public ResponseEntity<?> markAllRead() {
        User user = requireUser();
        notificationService.markAllRead(user);
        return ResponseEntity.ok(ApiResponse.ok("All marked as read."));
    }

    private Map<String, Object> notificationView(Notification n) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", n.getId());
        v.put("type", n.getType());
        v.put("message", n.getMessage());
        v.put("read", n.isRead());
        v.put("createdAt", n.getCreatedAt().toString());
        v.put("tokenId", n.getToken() == null ? null : n.getToken().getId());
        return v;
    }

    /** Active services for an organization (used by token form). */
    @GetMapping("/orgs/{orgId}/services")
    public ResponseEntity<?> servicesForOrg(@PathVariable Long orgId) {
        requireUser();
        List<Map<String, Object>> views = queueServiceService.findActiveByOrganization(orgId).stream()
                .map(s -> {
                    Map<String, Object> v = new LinkedHashMap<String, Object>();
                    v.put("id", s.getId());
                    v.put("name", s.getName());
                    v.put("description", s.getDescription());
                    v.put("avgServiceTime", s.getAverageServiceTime());
                    return v;
                }).toList();
        return ResponseEntity.ok(ApiResponse.ok("ok", views));
    }

    // ---------------- Staff endpoints ----------------

    @GetMapping("/staff/counters")
    public ResponseEntity<?> staffCounters() {
        User user = requireUser();
        requireStaffOrAdmin(user);
        List<Map<String, Object>> views = new ArrayList<>();
        for (Counter c : tokenService.staffCounters(user)) {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", c.getId());
            v.put("name", c.getName());
            v.put("counterNumber", c.getCounterNumber());
            v.put("status", c.getStatus().name());
            v.put("organizationName", c.getOrganization().getName());
            // current token at this counter
            List<Token> active = counterActiveTokens(c);
            v.put("currentToken", active.isEmpty() ? null : tokenService.tokenView(active.get(0)));
            views.add(v);
        }
        return ResponseEntity.ok(ApiResponse.ok("ok", views));
    }

    private List<Token> counterActiveTokens(Counter c) {
        return tokenRepository.findByCounterAndStatusIn(c,
                List.of(TokenStatus.CALLED, TokenStatus.SERVING));
    }

    @GetMapping("/staff/queue")
    public ResponseEntity<?> staffQueue(@RequestParam Long serviceId) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        QueueService service = queueServiceService.findById(serviceId);
        // staff must have a counter in the same org
        boolean allowed = user.getRole() == Role.ADMIN || tokenService.staffCounters(user).stream()
                .anyMatch(c -> c.getOrganization().getId().equals(service.getOrganization().getId()));
        if (!allowed) throw new AppException("You are not authorized for this queue.");
        return ResponseEntity.ok(ApiResponse.ok("ok", tokenService.queueViewForService(serviceId)));
    }

    @GetMapping("/staff/dashboard-data")
    public ResponseEntity<?> staffDashboardData() {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Map<String, Object> data = tokenService.staffDashboardData(user);
        // convert entity queues to JSON-safe views (null-safe: staff/admin may have no counters)
        @SuppressWarnings("unchecked")
        Map<Long, List<Token>> queues = data.get("queues") == null
                ? Map.of() : (Map<Long, List<Token>>) data.get("queues");
        Map<String, Object> out = new LinkedHashMap<>();
        Organization org = (Organization) data.get("organization");
        out.put("organization", org == null ? null : Map.of(
                "id", org.getId(), "name", org.getName(), "location", org.getLocation()));
        @SuppressWarnings("unchecked")
        List<Counter> counters = data.get("counters") == null
                ? List.of() : (List<Counter>) data.get("counters");
        List<Map<String, Object>> counterViews = new ArrayList<>();
        for (Counter c : counters) {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("id", c.getId());
            v.put("name", c.getName());
            v.put("counterNumber", c.getCounterNumber());
            v.put("status", c.getStatus().name());
            List<Token> active = counterActiveTokens(c);
            v.put("currentToken", active.isEmpty() ? null : tokenService.tokenView(active.get(0)));
            counterViews.add(v);
        }
        out.put("counters", counterViews);
        @SuppressWarnings("unchecked")
        List<QueueService> services = data.get("services") == null
                ? List.of() : (List<QueueService>) data.get("services");
        List<Map<String, Object>> serviceViews = new ArrayList<>();
        Map<String, List<Map<String, Object>>> queueViews = new LinkedHashMap<>();
        for (QueueService s : services) {
            Map<String, Object> sv = new LinkedHashMap<>();
            sv.put("id", s.getId());
            sv.put("name", s.getName());
            sv.put("avgServiceTime", s.getAverageServiceTime());
            serviceViews.add(sv);
            List<Token> waiting = queues.getOrDefault(s.getId(), List.of());
            queueViews.put(String.valueOf(s.getId()), waiting.stream()
                    .map(t -> { Map<String, Object> tv = tokenService.tokenView(t);
                        tv.put("userName", t.getUser().getFullName()); return tv; })
                    .toList());
        }
        out.put("services", serviceViews);
        out.put("queues", queueViews);
        return ResponseEntity.ok(ApiResponse.ok("ok", out));
    }

    @PostMapping("/staff/call-next")
    public ResponseEntity<?> callNext(@RequestParam Long counterId, @RequestParam Long serviceId) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Token t = tokenService.callNext(user, counterId, serviceId);
        return ResponseEntity.ok(ApiResponse.ok("Called " + t.getTokenNumber(), tokenService.tokenView(t)));
    }

    @PostMapping("/staff/call/{tokenId}")
    public ResponseEntity<?> callSpecific(@PathVariable Long tokenId, @RequestParam Long counterId) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Token t = tokenService.callSpecific(user, tokenId, counterId);
        return ResponseEntity.ok(ApiResponse.ok("Called " + t.getTokenNumber(), tokenService.tokenView(t)));
    }

    @PostMapping("/staff/start/{tokenId}")
    public ResponseEntity<?> start(@PathVariable Long tokenId) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Token t = tokenService.startService(user, tokenId);
        return ResponseEntity.ok(ApiResponse.ok("Service started.", tokenService.tokenView(t)));
    }

    @PostMapping("/staff/complete/{tokenId}")
    public ResponseEntity<?> complete(@PathVariable Long tokenId) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Token t = tokenService.completeService(user, tokenId);
        return ResponseEntity.ok(ApiResponse.ok("Service completed.", tokenService.tokenView(t)));
    }

    @PostMapping("/staff/skip/{tokenId}")
    public ResponseEntity<?> skip(@PathVariable Long tokenId) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Token t = tokenService.skipToken(user, tokenId);
        return ResponseEntity.ok(ApiResponse.ok("Token skipped.", tokenService.tokenView(t)));
    }

    @PostMapping("/staff/counter/{counterId}/status")
    public ResponseEntity<?> counterStatus(@PathVariable Long counterId,
                                           @RequestParam String status) {
        User user = requireUser();
        requireStaffOrAdmin(user);
        Counter c = tokenService.setCounterStatus(user, counterId, CounterStatus.valueOf(status));
        return ResponseEntity.ok(ApiResponse.ok("Counter " + c.getCounterNumber() + " is " + c.getStatus() + "."));
    }

    // ---------------- Admin endpoints ----------------

    @GetMapping("/admin/analytics")
    public ResponseEntity<?> analytics() {
        User user = requireUser();
        if (user.getRole() != Role.ADMIN) throw new AppException("Admin only");
        return ResponseEntity.ok(ApiResponse.ok("ok", analyticsService.dashboardStats()));
    }

    // ---------------- helpers ----------------

    private User requireUser() {
        User user = currentUser.get();
        if (user == null) throw new AppException("Not authenticated");
        return user;
    }

    private void requireStaffOrAdmin(User user) {
        if (user.getRole() != Role.STAFF && user.getRole() != Role.ADMIN) {
            throw new AppException("Staff access required");
        }
    }
}
