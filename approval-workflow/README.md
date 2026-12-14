# Approval Workflow Management System

Production-style REST API backend built with **Java 24**, **Spring Boot 3.5.7**, **Spring Security**, **Spring Data MongoDB (MongoDB Atlas)**, **JWT in HttpOnly Cookies**, **CSRF Protection (`XSRF-TOKEN` / `X-XSRF-TOKEN`)**, **Swagger / OpenAPI**, and **Gradle Wrapper**.

---

## Architecture & Database Design

This project strictly uses **only two root MongoDB collections**:
1. `users` — stores user accounts, BCrypt password hashes, roles (`ADMIN`, `REVIEWER`, `USER`), active status, active request count, login timestamps, and optimistic version.
2. `requests` — stores approval requests with **embedded sub-documents** for:
   - `createdBy` (creator snapshot with MongoDB `ObjectId` + name)
   - `assignedReviewer` (reviewer snapshot with MongoDB `ObjectId` + name)
   - `sla` (3-day due date, breach flag, breach timestamp)
   - `decision` (outcome, actor snapshot, reason, timestamp)
   - `history` (full audit trail of every workflow action)

Request numbers follow `REQ-YYYY-UUID` backed by a unique index on `requests.requestNo` (no separate counter collection).

### Package Layout (`com.example.approval`)
- `config` — OpenAPI / Swagger configuration
- `controller` — `AuthController`, `UserController`, `RequestController`
- `dto` — `auth`, `user`, `request`, and `common` (`ApiResponse`, `ApiErrorResponse`, `PageResponseDto`)
- `exception` — `BadRequestException`, `ForbiddenException`, `ResourceNotFoundException`, `ConflictException`, `GlobalExceptionHandler`
- `mapper` — `DtoMapper`
- `model` & `model.enums` — `User`, `ApprovalRequest`, and enums (`Role`, `RequestCategory`, `RequestPriority`, `RequestStatus`, `DecisionOutcome`, `ActorRole`, `HistoryAction`)
- `repository` — `UserRepository`, `RequestRepository`
- `security` — `UserPrincipal`, `CustomUserDetailsService`, `JwtService`, `JwtAuthenticationFilter`, `CsrfCookieFilter`, `SecurityConfig`
- `service` — `AuthService`, `UserService`, `RequestService`, `RequestNumberService`

---

## Configuring MongoDB Atlas & Environment Variables (Windows PowerShell)

Never hardcode database credentials or JWT secrets in source files. Configure them as environment variables in **Windows PowerShell** before running the application:

```powershell
# 1. Required: Your MongoDB Atlas connection string (replace placeholders with your credentials & cluster)
$env:MONGODB_URI = "mongodb+srv://<username>:<password>@<cluster-url>/approval_flow_db?retryWrites=true&w=majority"

# 2. Recommended: Base64-encoded HMAC secret (must decode to at least 32 bytes / 256 bits)
$bytes = New-Object byte[] 48
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)

# 3. Optional settings
$env:JWT_EXPIRATION_MS = "3600000"
$env:COOKIE_SECURE = "false"   # Set "true" when deployed behind HTTPS
$env:PORT = "8080"
```

See `.env.example` for the full list of supported variables.

---

## Running & Testing with Gradle Wrapper

### 1. Run Automated Tests (No Local MongoDB Required)
```powershell
.\gradlew.bat test
```

### 2. Build the Application
```powershell
.\gradlew.bat clean build
```

### 3. Import Sample Data into MongoDB Atlas (Optional)
Seed files are located in `sample-data/users.json` and `sample-data/requests.json`:
```powershell
mongoimport --uri="$env:MONGODB_URI" --collection=users --jsonArray --file=sample-data/users.json
mongoimport --uri="$env:MONGODB_URI" --collection=requests --jsonArray --file=sample-data/requests.json
```
*(Or import them via **MongoDB Compass** into the `approval_flow_db` database.)*

### 4. Start the Application
```powershell
.\gradlew.bat bootRun
```

Once running:
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI JSON:** `http://localhost:8080/v3/api-docs`

---

## Seeded Sample Accounts

All users in `sample-data/users.json` have the BCrypt-hashed password: **`Password@123`**

| Email | Name | Role | Active |
|---|---|---|---|
| `admin@approvalflow.test` | Priya Sharma | `ADMIN` | Yes |
| `ravi.reviewer@approvalflow.test` | Ravi Kumar | `REVIEWER` | Yes |
| `meena.reviewer@approvalflow.test` | Meena Iyer | `REVIEWER` | Yes |
| `asha@approvalflow.test` | Asha Nair | `USER` | Yes |
| `karthik@approvalflow.test` | Karthik Raj | `USER` | Yes |
| `divya@approvalflow.test` | Divya Menon | `USER` | Yes |
| `suresh@approvalflow.test` | Suresh Babu | `USER` | **No** (returns `401`) |

---

## Security & CSRF Flow

1. **JWT in HttpOnly Cookie:** `POST /api/auth/login` sets an `HttpOnly`, `SameSite=Lax` cookie named `accessToken`. The JWT is **never** returned in the JSON response body and cannot be read by browser JavaScript.
2. **CSRF Double-Submit Cookie:** `GET /api/auth/csrf` (and Swagger UI page loads) sets a readable `XSRF-TOKEN` cookie. Every state-changing request (`POST`, `PUT`, `PATCH`, `DELETE`) must send that value in the `X-XSRF-TOKEN` header.
3. **Swagger UI:** Configured with `springdoc.swagger-ui.csrf.enabled=true`, so Swagger automatically echoes the `XSRF-TOKEN` cookie into `X-XSRF-TOKEN`.

---

## REST API Endpoints

### Auth (`/api/auth`)
- `GET /api/auth/csrf` — Issue `XSRF-TOKEN` cookie and return token metadata
- `POST /api/auth/register` — Register a new active `USER` (`201`, `409` on duplicate email)
- `POST /api/auth/login` — Authenticate with email/password and set HttpOnly `accessToken` cookie
- `POST /api/auth/logout` — Clear `accessToken` cookie
- `GET /api/auth/me` — Get currently authenticated user profile

### Users (`/api/users`) — `ADMIN` (except `/me`)
- `GET /api/users/me` — Get own profile
- `GET /api/users` — List users with filtering (`role`, `active`, `search`), sorting, and pagination
- `GET /api/users/{id}` — Get user by ID
- `POST /api/users` — Create user with specified role (`ADMIN`)
- `PUT /api/users/{id}` — Update user name/email (`ADMIN`)
- `PATCH /api/users/{id}/activate` — Activate user (`ADMIN`)
- `PATCH /api/users/{id}/deactivate` — Deactivate user (`ADMIN`)
- `PATCH /api/users/{id}/role` — Change another user's role (`ADMIN`; self-role changes blocked with `403`)

### Approval Requests (`/api/requests`)
- `POST /api/requests` — Create a `DRAFT` request
- `GET /api/requests` — List requests with filtering (`status`, `priority`, `category`, `createdByUserId`, `assignedReviewerId`, `archived`, `search`), sorting (`sortBy`, `sortDir`), and pagination (`page`, `size`)
- `GET /api/requests/by-user/{userId}` — List requests created by a specific user
- `GET /api/requests/{id}` — View request details
- `PUT /api/requests/{id}` — Update own `DRAFT` request
- `PATCH /api/requests/{id}/submit` — Submit own `DRAFT` → `PENDING` (sets 3-day SLA)
- `PATCH /api/requests/{id}/assign` — Assign a `REVIEWER` (`ADMIN` only; body: `{"reviewerId":"..."}`)
- `PATCH /api/requests/{id}/approve` — Approve `PENDING`/`ESCALATED` request (assigned `REVIEWER` or `ADMIN`)
- `PATCH /api/requests/{id}/reject` — Reject `PENDING`/`ESCALATED` request (assigned `REVIEWER` or `ADMIN`)
- `PATCH /api/requests/{id}/escalate` — Escalate overdue `PENDING` request (`REVIEWER` or `ADMIN`)
- `PATCH /api/requests/{id}/close` — Close `APPROVED`/`REJECTED` request (`ADMIN`)
- `PATCH /api/requests/{id}/archive` — Archive `CLOSED` request (`ADMIN`)
- `DELETE /api/requests/{id}` — Soft-delete `DRAFT` request (creator or `ADMIN`)

---

## Testing with PowerShell (`Invoke-WebRequest` / `curl.exe`)

```powershell
$baseUrl = "http://localhost:8080"

# 1. Fetch CSRF token and initialize WebSession cookie jar
$csrfResp = Invoke-RestMethod -Uri "$baseUrl/api/auth/csrf" -SessionVariable session
$xsrf = $csrfResp.token

# 2. Login as Asha (stores HttpOnly accessToken cookie inside $session)
$loginBody = '{"email":"asha@approvalflow.test","password":"Password@123"}'
Invoke-RestMethod -Method Post -Uri "$baseUrl/api/auth/login" `
  -WebSession $session -Headers @{ "X-XSRF-TOKEN" = $xsrf } `
  -ContentType "application/json" -Body $loginBody

# 3. Create a DRAFT request
$reqBody = '{"title":"New Workstation","description":"16GB RAM laptop","category":"IT","priority":"HIGH"}'
$created = Invoke-RestMethod -Method Post -Uri "$baseUrl/api/requests" `
  -WebSession $session -Headers @{ "X-XSRF-TOKEN" = $xsrf } `
  -ContentType "application/json" -Body $reqBody
$requestId = $created.data.id

# 4. Submit DRAFT -> PENDING
Invoke-RestMethod -Method Patch -Uri "$baseUrl/api/requests/$requestId/submit" `
  -WebSession $session -Headers @{ "X-XSRF-TOKEN" = $xsrf }

# 5. List own requests
Invoke-RestMethod -Method Get -Uri "$baseUrl/api/requests?page=0&size=10" -WebSession $session
```
