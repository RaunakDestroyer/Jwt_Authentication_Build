# JWT Authentication Service

A stateless authentication and authorization REST API built with **Spring Boot 3, Spring Security 6 and MySQL**.
It issues short-lived **JWT access tokens** and long-lived **refresh tokens** that are stored server-side, so sessions can be ended at logout: something a plain JWT setup cannot do.

**Tech stack:** Java 17 · Spring Boot 3.4 · Spring Security · Spring Data JPA / Hibernate · MySQL · jjwt 0.11.5 · MapStruct · Lombok · Bean Validation · Maven

## Highlights

- **Access + refresh token model**: a short-lived JWT for API calls, and a database-backed refresh token to get a new JWT without logging in again.
- **Logout**: single-device logout, logout-all-devices, and automatic logout when an admin changes a user's role.
- **Role-based access control** (`USER`, `ADMIN`) enforced with `@PreAuthorize("hasRole('ADMIN')")`.
- **Secure by default:** BCrypt password hashing, secrets only via environment variables, server-side role assignment (no privilege escalation at signup), startup check that rejects a weak JWT secret.
- **Clean layered design:** Controller → Service → Repository, DTOs + MapStruct, centralized exception handling with a consistent JSON error format (including 401/403 raised inside the security filter chain).

---

## Architecture

```mermaid
flowchart LR
    Client([Client / Postman / Frontend])

    subgraph Spring Boot Application
        direction TB
        F["JwtAuthenticationFilter<br/>(validates access token)"]
        SC["Spring Security<br/>filter chain + @PreAuthorize"]
        C["Controllers<br/>Auth / User / Admin"]
        S["Services<br/>AuthService, RefreshTokenService, UserService"]
        U["JwtUtil<br/>(sign / verify HS256)"]
        R["Repositories<br/>(Spring Data JPA)"]
        E["GlobalExceptionHandler<br/>+ JsonSecurityErrorHandler"]
    end

    DB[(MySQL<br/>users, refresh_tokens)]

    Client -->|HTTP + Bearer token| F
    F --> SC --> C --> S
    S --> U
    S --> R --> DB
    F -.->|loads user| R
    C -.->|errors| E
    SC -.->|401 / 403| E
```

**Request lifecycle for a protected endpoint:** the filter extracts the `Bearer` token → `JwtUtil` verifies signature and expiry → the user is loaded from the DB (so role changes apply immediately) → Spring Security checks URL rules and `@PreAuthorize` → the controller runs. Any failure becomes a JSON `401` or `403`.

---

## How the JWT flow works

### 1. The two tokens

| | Access token | Refresh token |
|---|---|---|
| **Format** | JWT (signed, HS256) | Random UUID string, **not** a JWT |
| **Lifetime** | 10 minutes (configurable) | 7 days (configurable) |
| **Sent to** | Every API call: `Authorization: Bearer <token>` | Only `/auth/refresh` and `/auth/logout` |
| **Stored server-side?** | No (stateless, verified by signature) | Yes, in the `refresh_tokens` table (token, expiry date, user) |
| **Can be revoked?** | Not individually; it just expires quickly | Yes, by deleting the row |

**Why two?** A JWT is verified without a database lookup, which makes it fast and stateless, but it cannot be recalled before it expires. So the access token is kept very short-lived (a stolen one is useful for minutes), while the refresh token lives longer but is stored in the database so it can be deleted at logout. The user stays logged in for days without a long-lived bearer credential floating around.

An access token carries these claims: `sub` (username), `userId`, `role`, `iat`, `exp`.

### 2. Login

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant DB as MySQL

    C->>A: POST /auth/login {username, password}
    A->>DB: load user
    A->>A: BCrypt verify password
    A->>DB: save refreshToken (UUID, expiryDate, user)
    A-->>C: 200 {accessToken, refreshToken, expiresIn}
```

### 3. Calling a protected API

```mermaid
sequenceDiagram
    participant C as Client
    participant F as JwtAuthenticationFilter
    participant API as Controller
    C->>F: GET /users/me  (Authorization: Bearer accessToken)
    F->>F: verify signature + expiry
    F->>F: load user, set SecurityContext
    F->>API: authorized request
    API-->>C: 200 user data
    Note over C,F: Invalid / expired token -> 401 (JSON)<br/>Valid token, wrong role -> 403 (JSON)
```

### 4. Refresh

When the access token expires (a `401`), the client calls `/auth/refresh` with its refresh token and gets a **new access token**. The refresh token itself stays the same until it expires (7 days) or the user logs out.

```mermaid
sequenceDiagram
    participant C as Client
    participant A as API
    participant DB as MySQL

    C->>A: POST /auth/refresh {refreshToken}
    A->>DB: findByToken(refreshToken)
    alt found and not expired
        A-->>C: 200 {new accessToken, same refreshToken}
    else not found
        A-->>C: 401 "Invalid refresh token"
    else expired
        A->>DB: delete the token
        A-->>C: 401 "Refresh token expired, please log in again"
    end
```

`RefreshTokenService` has just a few methods: `createRefreshToken(user)`, `findByToken(token)`, `verifyExpiration(token)`, `deleteToken(token)` and `deleteAllForUser(user)`.

### 5. Logout

| Action | Endpoint | Effect |
|---|---|---|
| Log out this device | `POST /auth/logout` | Deletes the presented refresh token. Idempotent (always `204`). |
| Log out everywhere | `POST /auth/logout-all` | Deletes all of the caller's refresh tokens. |
| Role changed by admin | `PUT /admin/users/{id}/role` | Deletes that user's refresh tokens, so they must log in again. |

> **Honest limitation:** an already-issued access token stays valid until it expires (max 10 minutes), which is the standard trade-off of stateless JWTs. To reduce the window, keep the access lifetime short. Role changes still take effect immediately, because the filter reads the role from the database rather than trusting the token's `role` claim.

---

## API endpoints

| Method | Path | Auth | Description |
|---|---|---|---|
| `POST` | `/auth/register` | Public | Create an account (always role `USER`). Returns `201`. |
| `POST` | `/auth/login` | Public | Returns access token + refresh token. |
| `POST` | `/auth/refresh` | Public (needs refresh token) | Checks the refresh token and returns a new access token (same refresh token). |
| `POST` | `/auth/logout` | Public (needs refresh token) | Deletes the refresh token. `204`. |
| `POST` | `/auth/logout-all` | Access token | Deletes all of the caller's refresh tokens. `204`. |
| `GET` | `/auth/validate` | Header `Authorization: Bearer` | Validates an access token and returns the user (for other services). |
| `GET` | `/users/me` | `USER` or `ADMIN` | Current user's profile. |
| `GET` | `/admin/users` | `ADMIN` | List all users. |
| `PUT` | `/admin/users/{id}/role` | `ADMIN` | Change a user's role (`USER` / `ADMIN`). |

### Status codes

| Code | Meaning |
|---|---|
| `400` | Validation failed or malformed body |
| `401` | Missing/invalid/expired access token, bad credentials, unknown/expired refresh token |
| `403` | Authenticated but not allowed (e.g. a `USER` calling `/admin/**`) |
| `404` | Resource not found |
| `409` | Username already taken |

Errors share one shape:

```json
{ "timeStamp": "2026-12-06T15:20:00", "error": "Validation failed: password must be 8-72 characters", "statusCode": "BAD_REQUEST" }
```

---

## Getting started

### Prerequisites

- JDK 17+
- Maven 3.9+ (or your IDE's Maven)
- MySQL 8 with an empty schema, e.g. `CREATE DATABASE food_delivery_db;`

### Configuration

Secrets are **never** committed. `application.properties` only references variables such as `${DB_PASSWORD}`; the values live in a git-ignored **`.env`** file in the project root, which Spring Boot loads automatically (`spring.config.import=optional:file:./.env[.properties]`). Real OS environment variables, if set, override the `.env` values.

1. Copy the template: `Copy-Item .env.example .env`
2. Fill in your values in `.env`.

| Variable | Required | Default | Description |
|---|---|---|---|
| `DB_PASSWORD` | yes | n/a | MySQL password |
| `JWT_SECRET` | yes | n/a | HMAC key, **at least 32 characters** (the app refuses to start otherwise) |
| `DB_URL` | no | `jdbc:mysql://localhost:3306/food_delivery_db` | JDBC URL |
| `DB_USERNAME` | no | `root` | MySQL user |
| `SERVER_PORT` | no | `8081` | HTTP port |
| `JWT_ACCESS_EXPIRATION_MS` | no | `600000` (10 min) | Access token lifetime |
| `JWT_REFRESH_EXPIRATION_MS` | no | `604800000` (7 days) | Refresh token lifetime |

Generate a strong `JWT_SECRET` in PowerShell:

```powershell
$b = New-Object byte[] 64; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

#### Alternative: set OS environment variables (no `.env` file)

You can skip the `.env` file and provide the variables through the operating system instead. They take precedence over `.env` if both exist.

**PowerShell, current terminal session only** (lost when you close the window):

```powershell
$env:DB_PASSWORD = "your-db-password"
$env:JWT_SECRET  = "a-random-string-of-at-least-32-characters"
mvn spring-boot:run
```

**PowerShell, permanent for your user** (open a **new** terminal afterwards for it to take effect):

```powershell
setx DB_PASSWORD "your-db-password"
setx JWT_SECRET  "a-random-string-of-at-least-32-characters"
```

**macOS / Linux:**

```bash
export DB_PASSWORD="your-db-password"
export JWT_SECRET="a-random-string-of-at-least-32-characters"
mvn spring-boot:run
```

**IDE (IntelliJ / Eclipse / VS Code):** add the same variables in the run configuration's *Environment variables* field, e.g. `DB_PASSWORD=your-db-password;JWT_SECRET=...`.

### Run

Start the app from the project root (the `.env` file is read from the working directory):

```powershell
mvn spring-boot:run
```

The API starts on `http://localhost:8081`. Tables (`user`, `refresh_tokens`) are created automatically.

> **Upgrading from the old rotation version?** The `refresh_tokens` table changed shape, and `ddl-auto=update` does not drop old columns. Run `DROP TABLE refresh_tokens;` once before starting; Hibernate recreates it. (This only logs everyone out.)

### Creating the first admin

Registration always creates a `USER`, so the first admin is promoted directly in the database. Register normally, then run:

```sql
UPDATE `user` SET role = 'ADMIN' WHERE username = 'your-username';
```

Log in again to use the admin endpoints. After that, this admin can promote or demote other users through `PUT /admin/users/{id}/role`.

### Try it

```powershell
# Register (role is always USER)
curl.exe -X POST http://localhost:8081/auth/register -H "Content-Type: application/json" `
  -d '{\"username\":\"alice\",\"password\":\"Passw0rd!23\",\"email\":\"alice@example.com\"}'

# Login -> copy accessToken and refreshToken from the response
curl.exe -X POST http://localhost:8081/auth/login -H "Content-Type: application/json" `
  -d '{\"username\":\"alice\",\"password\":\"Passw0rd!23\"}'

# Call a protected endpoint
curl.exe http://localhost:8081/users/me -H "Authorization: Bearer <accessToken>"

# Admin-only endpoint as a USER -> 403
curl.exe -i http://localhost:8081/admin/users -H "Authorization: Bearer <accessToken>"

# Refresh -> new access token, same refresh token
curl.exe -X POST http://localhost:8081/auth/refresh -H "Content-Type: application/json" `
  -d '{\"refreshToken\":\"<refreshToken>\"}'

# Logout -> the refresh token is deleted; refreshing with it now returns 401
curl.exe -X POST http://localhost:8081/auth/logout -H "Content-Type: application/json" `
  -d '{\"refreshToken\":\"<refreshToken>\"}'
```

---

## Testing all endpoints with Postman

### 1. Setup

1. Make sure MySQL is running, the schema exists (`CREATE DATABASE food_delivery_db;`) and the app is started (`mvn spring-boot:run`). Wait for the log line `Started JwtAuthenticationBuild`.
2. Install [Postman](https://www.postman.com/downloads/).
3. Create an **Environment** named `JWT Local` (top-right environment dropdown, then *Environments*, then *+*) with these variables:

   | Variable | Initial value |
   |---|---|
   | `baseUrl` | `http://localhost:8081` |
   | `accessToken` | *(leave empty)* |
   | `refreshToken` | *(leave empty)* |

4. Select `JWT Local` as the active environment.
5. Create a **Collection** named `JWT Auth`. Open its **Authorization** tab, set the type to **Bearer Token** and the token to `{{accessToken}}`. Every request in the collection that is set to *Inherit auth from parent* will now send the current access token automatically.
6. For every request below: method and URL as shown, and for `POST`/`PUT` set **Body → raw → JSON** (Postman adds `Content-Type: application/json`).

### 2. Auto-save the tokens (one-time scripts)

Add this to the **Scripts → Post-response** tab (called *Tests* in older Postman versions) of the **Login** and **Refresh** requests, so you never copy tokens by hand:

```javascript
const res = pm.response.json();
pm.environment.set("accessToken", res.accessToken);
pm.environment.set("refreshToken", res.refreshToken);
```

### 3. Requests, in order

Run them top to bottom the first time.

| # | Request | Auth | Body | Expected |
|---|---|---|---|---|
| 1 | `POST {{baseUrl}}/auth/register` | No Auth | `{"username":"alice","password":"Passw0rd!23","email":"alice@example.com"}` | `201`, returns `id`, `username`, `email` |
| 2 | `POST {{baseUrl}}/auth/login` | No Auth | `{"username":"alice","password":"Passw0rd!23"}` | `200`, returns `accessToken`, `refreshToken`, `expiresIn`; the script saves both |
| 3 | `GET {{baseUrl}}/users/me` | Inherit (Bearer) | none | `200`, your profile with role `USER` |
| 4 | `GET {{baseUrl}}/auth/validate` | Inherit (Bearer) | none | `200`, same user data |
| 5 | `GET {{baseUrl}}/admin/users` | Inherit (Bearer) | none | **`403`** (a `USER` is not allowed) |
| 6 | `POST {{baseUrl}}/auth/refresh` | No Auth | `{"refreshToken":"{{refreshToken}}"}` | `200`, a **new** `accessToken` and the **same** `refreshToken`; the script saves them |
| 7 | `POST {{baseUrl}}/auth/logout-all` | Inherit (Bearer) | none | `204` |
| 8 | `POST {{baseUrl}}/auth/logout` | No Auth | `{"refreshToken":"{{refreshToken}}"}` | `204` (safe to repeat) |

Use **No Auth** on requests that are public, so an expired access token does not get in the way.

### 4. Test the admin endpoints

Registration always creates a `USER`, so promote your account once in MySQL (see [Creating the first admin](#creating-the-first-admin)):

```sql
UPDATE `user` SET role = 'ADMIN' WHERE username = 'alice';
```

Then **log in again** (request 2) to get fresh tokens and run:

| Request | Body | Expected |
|---|---|---|
| `GET {{baseUrl}}/admin/users` | none | `200`, list of all users |
| `GET {{baseUrl}}/users/me` | none | `200`, note your `id` for the next call |
| `PUT {{baseUrl}}/admin/users/2/role` (use another user's id) | `{"role":"ADMIN"}` | `200`, user with the new role; that user's refresh tokens are deleted |
| `PUT {{baseUrl}}/admin/users/2/role` | `{"role":"USER"}` | `200`, user is a `USER` again |

### 5. Negative and security tests

These are good to demonstrate in an interview.

| Scenario | How | Expected |
|---|---|---|
| Duplicate username | Run request 1 twice | `409` |
| Validation | Register with `"password":"123"` or `"email":"nope"` | `400` with the messages listed |
| Wrong password | Login with a bad password | `401` |
| No token | Call `/users/me` with **No Auth** | `401` (JSON) |
| Garbage token | Call `/users/me` with Bearer token `abc` | `401` (JSON, not a 500) |
| Privilege escalation | Register with an extra `"role":"ADMIN"` field | `201`, but `/users/me` still shows `USER` (the field is ignored) |
| Wrong role | Call `/admin/users` as a `USER` | `403` |
| Invalid role value | `PUT .../role` with `{"role":"SUPERUSER"}` | `400` |
| Unknown user | `PUT /admin/users/99999/role` as admin | `404` |
| Unknown refresh token | Send `{"refreshToken":"abc"}` to `/auth/refresh` | `401` "Invalid refresh token" |
| Logout deletes the token | Log in, log out (request 8), then refresh with that same token | `401` |
| Expired refresh token | Set `JWT_REFRESH_EXPIRATION_MS=10000` in `.env`, restart, log in, wait 11 seconds, call `/auth/refresh` | `401` "Refresh token expired, please log in again" (the row is deleted) |
| Expired access token | Set `JWT_ACCESS_EXPIRATION_MS=10000` in `.env`, restart, log in, wait 11 seconds, call `/users/me` | `401`; then refresh to get a new access token and call it again for `200` |

### 6. Troubleshooting

| Symptom | Likely cause |
|---|---|
| App fails with `Could not resolve placeholder 'DB_PASSWORD'` or `'JWT_SECRET'` | The variable is not set, or the app was not started from the project root so `.env` was not found |
| App fails with `jwt.secret (JWT_SECRET) must be at least 32 characters long` | The secret is too short |
| `Access denied for user 'root'` at startup | Wrong `DB_PASSWORD` or `DB_USERNAME` |
| `Unknown database 'food_delivery_db'` | Create the schema first |
| `401` right after logging in | Postman is sending an old `accessToken`: re-run Login, and check the environment is selected |
| `403` on `/admin/**` after promoting yourself | The `UPDATE` did not match your username (check `SELECT username, role FROM \`user\`;`), or Postman is still sending a token from a different user. The role is read from the database on each request, so no re-login should be needed, but logging in again is a quick way to rule out a stale token |

---

## Project structure

```
src/main/java/com/jwtAuthenticationBuild
├── Controller   AuthController, UserController, AdminController
├── Service      AuthService, RefreshTokenService, UserService, CustomUserDetailsService
├── Security     WebSecurityConfig, JwtAuthenticationFilter, JwtUtil, CustomUserDetails, JsonSecurityErrorHandler
├── Entity       User, RefreshToken, Role
├── Repository   UserRepository, RefreshTokenRepository
├── DTO          request / response objects (validated with Bean Validation)
├── Mapper       MapStruct mappers
└── Exception    GlobalExceptionHandler, ApiError, custom exceptions
```

## Security design decisions

| Decision | Reason |
|---|---|
| Short access token (10 min) | Limits the damage window of a stolen token |
| Refresh tokens stored in the DB with an expiry date | They can be deleted at logout, unlike a JWT |
| Role read from DB on each request | Demotions apply immediately, not after token expiry |
| Role never accepted from the client at signup | Prevents self-promotion to `ADMIN` |
| BCrypt, password max 72 chars | BCrypt ignores bytes past 72 |
| CSRF disabled | The API is stateless and uses an `Authorization` header, not cookies |
| Fail-fast on weak `JWT_SECRET` | HS256 requires at least 256 bits of key |
| Generic 500 message, details only in server logs | No internal information leaks to clients |

## Roadmap

- Unit and integration tests (JUnit 5, Mockito, Testcontainers)
- Rate limiting / account lockout on `/auth/login`
- Refresh token rotation + reuse detection, and storing tokens hashed instead of in plain text
- Scheduled cleanup of expired refresh tokens
- Dockerfile + docker-compose, OpenAPI/Swagger docs, CI pipeline
- Asymmetric signing (RS256) so other services can verify tokens without the secret
