# Volna CRM — Lead Management Backend Module

A production-oriented Spring Boot REST API for multi-tenant CRM lead management with stateless JWT authentication, role-based access control (RBAC), Flyway schema migrations, and PostgreSQL data isolation.

## Tech Stack
- **Java 21** & **Spring Boot** (Web, Data JPA, Security, Validation)
- **PostgreSQL** with **Flyway** versioned SQL migrations
- **JJWT (0.12.6)** for stateless HMAC-SHA256 JWT authentication
- **JUnit 5 & Spring MockMvc** for end-to-end integration testing

## Architecture & Key Design Decisions
- **Tenant Isolation:** Every authenticated JWT carries `userId`, `tenantId`, and `role`. All lead queries, updates, assignments, and deletes are strictly scoped by the caller's `tenantId`.
- **Database-Enforced Integrity:**
  - Composite foreign key `(tenant_id, assigned_user_id) -> users(tenant_id, id)` prevents cross-tenant lead assignment even at the SQL layer.
  - Partial unique index (`uq_leads_tenant_email_active WHERE deleted_at IS NULL`) prevents duplicate active leads per tenant while allowing email reuse after soft deletion.
- **Role-Based Access Control (RBAC):**
  - `USER`, `MANAGER`, and `ADMIN` can create, list/filter, view, and update leads within their tenant.
  - Only `MANAGER` and `ADMIN` can assign/unassign leads (`PATCH /api/v1/leads/{id}/assign`) or soft-delete leads (`DELETE /api/v1/leads/{id}`).

## Local Setup & Running

### 1. Prerequisites
- Java 21 (JDK)
- PostgreSQL 15+ running locally on port `5432`
- Create an empty database named `volna_crm`

### 2. Configuration
Update `src/main/resources/application.properties` or pass environment variables:
- `DB_URL` (default: `jdbc:postgresql://localhost:5432/volna_crm`)
- `DB_USERNAME` (default: `postgres`)
- `DB_PASSWORD` (default: `postgres123`)
- `JWT_SECRET` (Base64-encoded 256-bit key)

### 3. Run Application & Tests
```bash
# Run the application
./mvnw spring-boot:run

# Run integration tests
./mvnw test
```

## Seeded Test Accounts
When starting on an empty database, `DataSeeder` creates two tenants for testing isolation:

| Tenant | Email | Password | Role |
| :--- | :--- | :--- | :--- |
| Acme Corp | `admin@acme.com` | `Password@123` | `ADMIN` |
| Acme Corp | `manager@acme.com` | `Password@123` | `MANAGER` |
| Acme Corp | `user@acme.com` | `Password@123` | `USER` |
| Globex Inc | `admin@globex.com` | `Password@123` | `ADMIN` |

## API Endpoints

| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/login` | Public | Authenticate with email/password and obtain JWT |
| `POST` | `/api/v1/leads` | Authenticated | Create a new lead in caller's tenant |
| `GET` | `/api/v1/leads` | Authenticated | Paginated list with optional `status`, `source`, `assignedUserId`, and `search` filters |
| `GET` | `/api/v1/leads/{id}` | Authenticated | Fetch active lead details by ID |
| `PATCH` | `/api/v1/leads/{id}` | Authenticated | Partially update lead fields or status |
| `PATCH` | `/api/v1/leads/{id}/assign` | `ADMIN`, `MANAGER` | Assign or unassign lead to a user in the same tenant |
| `DELETE` | `/api/v1/leads/{id}` | `ADMIN`, `MANAGER` | Soft-delete a lead (`deleted_at` timestamp) |

---

## Task 02: Lead Activities & Follow-Ups

### Database Migration (`V4`)
`V4__create_lead_activities_and_follow_ups.sql` adds:
- Unique constraint `uq_leads_tenant_id_id` on `leads(tenant_id, id)` for tenant-scoped composite foreign keys.
- `lead_activities` — immutable interaction log with composite FKs to `leads` and `users`, indexed by `(tenant_id, lead_id, occurred_at DESC, id DESC)`.
- `lead_follow_ups` — actionable follow-up tasks with optimistic locking (`version`), audit columns (`completed_by/at`, `cancelled_by/at`), and work-queue indexes.

### Endpoints

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/leads/{leadId}/activities` | Log an immutable activity (`CALL`, `EMAIL`, `MEETING`, `NOTE`, `OTHER`). `occurredAt` defaults to UTC now. |
| `GET` | `/api/v1/leads/{leadId}/activities` | Paginated lead activity timeline (default `occurredAt DESC, id DESC`). |
| `POST` | `/api/v1/leads/{leadId}/follow-ups` | Schedule a `PENDING` follow-up (`priority`: `LOW`, `MEDIUM`, `HIGH`). |
| `GET` | `/api/v1/leads/{leadId}/follow-ups` | List follow-ups for a lead (`status`, `assignedTo`, `from`, `to`). |
| `GET` | `/api/v1/follow-ups` | Tenant-wide work queue (`status`, `assignedTo`, `priority`, `dueAfter`, `dueBefore`, `overdueOnly`). |
| `GET` | `/api/v1/follow-ups/{id}` | Fetch a single tenant-scoped follow-up. |
| `PATCH` | `/api/v1/follow-ups/{id}` | Partial update on `PENDING` follow-ups. Omitted fields stay unchanged; explicit `null` clears optional fields (`description`, `assignedTo`) and returns `400` on required fields. |
| `POST` | `/api/v1/follow-ups/{id}/complete` | Mark a `PENDING` follow-up as `COMPLETED` (`409` if already terminal). |
| `POST` | `/api/v1/follow-ups/{id}/cancel` | Mark a `PENDING` follow-up as `CANCELLED` (`409` if already terminal). |

### Key Design & Guardrails
- **Tenant Isolation:** Every lookup is scoped to `AuthenticatedUser.tenantId()` and backed by composite foreign keys; cross-tenant or soft-deleted resources return non-disclosing `404 Not Found`.
- **Deterministic Overdue Evaluation:** Uses an injectable `Clock.systemUTC()` bean (`ClockConfig`); `overdue` is `true` only when `status == PENDING` and `dueAt < now`.
- **Assignment RBAC:** `ADMIN` and `MANAGER` can assign/reassign follow-ups to any active user in the same tenant; `USER` can only self-assign or leave unassigned (`403 Forbidden` otherwise). Inactive or cross-tenant assignees return `400 Bad Request`.
- **Concurrency & Query Hygiene:** `@Version` optimistic locking returns `409 Conflict` on stale concurrent updates; paginated responses batch-load referenced users and leads (`findAllByTenantIdAndIdIn`) to avoid N+1 queries; pagination caps page size at `100` and validates sort fields (`400` on unknown fields).

### Running Tests
```bash
./mvnw test
```