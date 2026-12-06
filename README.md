# QueueFlow — Smart Digital Queue & Crowd Management System

A simple, traditional Java Full Stack application: **Spring Boot 3 + Spring MVC + Spring Data JPA + Hibernate + Spring Security + Thymeleaf + MySQL 8 + Bootstrap 5**.

## Features

- **Roles**: USER, STAFF, ADMIN — separate dashboards, enforced by Spring Security (`hasRole`/`hasAnyRole`) and backend checks, not just hidden links.
- **Auth**: username/password, BCrypt hashing, server-side sessions, CSRF protection, logout, role-based redirect after login.
- **Tokens**: per-service daily sequence (`G001`, `B002`…) generated server-side inside a transaction. Allocation is serialized with `PESSIMISTIC_WRITE` locks on the service row + a dedicated `token_sequences` table — no `MAX()+1` races, no duplicate token numbers, double-submit protection via user-row lock + active-token check.
- **Priority queue**: EMERGENCY > DISABLED > ELDERLY > NORMAL, FIFO inside each level. **Fairness/aging**: a token waiting ≥ 30 min is promoted one priority level so NORMAL users are not starved (see `QueueEngine`).
- **ETA**: `peopleAhead × avgServiceTime / activeCounters` (null when no counters are available).
- **Lifecycle**: WAITING → CALLED → SERVING → COMPLETED, plus WAITING/CALLED → SKIPPED and WAITING → CANCELLED, validated in `TokenService`.
- **Multi-user sync**: JavaScript polling (3–5 s) against REST-style `/api/**` endpoints. MySQL is the single source of truth; every dashboard polls the DB, so one user's action is reflected on all other dashboards without WebSockets. Polling pauses on hidden tabs and skips overlapping requests (`static/js/app.js`).
- **Notifications**: DB-backed, per-user, deduplicated, with unread count + dropdown on every dashboard.
- **Admin**: user/org/service/counter CRUD, staff-to-counter assignment, role management, Chart.js analytics (tokens/day, by service, peak hours, completion rate, live queue snapshot).

## Run

```powershell
cd queueflow
.\mvnw.cmd spring-boot:run    # Windows (Maven wrapper — no install needed)
# or: mvn spring-boot:run     # if Maven is installed
```

Requires MySQL 8 at `localhost:3306`, database `queueflow`, user `queueflow` / `queueflow123` (see `application.properties`).

DB credentials can be overridden with environment variables `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` — never commit real credentials.

Open http://localhost:8080

### Demo accounts (dev profile only — `spring.profiles.active=dev`)

| Role  | Username | Password  |
|-------|----------|-----------|
| ADMIN | admin    | admin123  |
| STAFF | staff    | staff123  |
| USER  | user     | user123   |
| USER  | alice    | alice123  |
| USER  | bob      | bob123    |

Seed data: **Kuppam General Hospital** with General Consultation, Billing, Pharmacy, Laboratory and 4 counters.

> Do NOT enable the `dev` profile in production — it creates privileged demo accounts.

## Project layout

```
com.queueflow
├── config/        SecurityConfig, DataSeeder (dev only)
├── controller/    AuthController, UserPageController, StaffPageController,
│                  AdminPageController, ApiController (JSON polling endpoints)
├── dto/           RegisterRequest, TokenGenerateRequest, ApiResponse
├── entity/        User, Organization, QueueService, Counter, Token,
│                  TokenSequence, Notification
├── enums/         Role, PriorityType, TokenStatus, CounterStatus
├── repository/    Spring Data JPA repositories
├── security/      CustomUserDetailsService
├── service/       TokenService (lifecycle), QueueEngine (scheduling),
│                  NotificationService, AnalyticsService, CRUD services
├── exception/     AppException + GlobalExceptionHandler (JSON for /api)
└── util/          CurrentUser
```

## Multi-user test scenario

1. Log in as `user`, `alice`, `bob` (separate browsers) → each takes a token for General Consultation.
2. Log in as `staff` → dashboard shows ordered queues per service.
3. CALL NEXT / START / COMPLETE / SKIP — every user dashboard updates within ~4 s via polling.
4. Log in as `admin` → analytics reflect all activity.

## Notes / limitations

- Polling = near-real-time (~3–5 s), not instant push. Documented trade-off vs WebSockets.
- SKIPPED is a terminal status (the customer can take a new token).
- A staff member's dashboard shows counters assigned to them; counters may span one organization.
