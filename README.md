<p align="center">
  <img src="https://res.cloudinary.com/deop9ytsv/image/upload/v1542422606/spring-boot-icon0_cf21dec4-5056-b3a8-49c015fd3bde6cb5.png" alt="Project Banner" />
</p>

<h2 align="center">Spring Template - Mono Project</h2>

<p align="center">
  This is a monolithic web application backend built with Spring Boot 4, structured using the Packaged by Feature approach. It supports secure authentication, authorization, user management, role-based permission control, and email notifications using templated emails.
</p>

<p align="center">
  <a href="#"><img src="https://img.shields.io/badge/Java-21-007396" /></a>
  <a href="#"><img src="https://img.shields.io/badge/SpringBoot-4.1-brightgreen" /></a>
  <a href="#"><img src="https://img.shields.io/badge/PostgreSQL-17-blue" /></a>
  <a href="#"><img src="https://img.shields.io/badge/Redis-7-red" /></a>
  <a href="#"><img src="https://img.shields.io/badge/Spotless-Google-orange" /></a>
</p>

Defaults are fine for local demos. Before any shared environment, follow [SECURITY.md](SECURITY.md).

---

## Overview

- Package-by-feature: `auth`, `user`, `article`, `email`, plus shared `app`
- JWT access/refresh (with `jti`) + Google OAuth2; refresh-token reuse revokes the whole session, sessions capped at 30 days
- Redis for application cache and token blacklist (atomic refresh consume)
- PostgreSQL + Flyway migrations
- CORS via `CORS_ALLOWED_ORIGINS` (localhost defaults on `dev`; empty on `prod` unless set; no credentials, Bearer only)
- Observability: `X-Request-Id` in every log line (MDC `requestId`, carried into `@Async`), ECS JSON logs on `prod`, Prometheus at `:8161/actuator/prometheus`
- Error tracking: Sentry for 5xx and other `ERROR` logs, tagged with `requestId`; off until `SENTRY_DSN` is set
- Docker image: layered jar, non-root, heap sized from the container limit (`JAVA_OPTS`)
- Spotless (Google Java Format) on Maven `validate`

---

## Stack

| Area | Choice |
|------|--------|
| Runtime | Java 21, Spring Boot 4.1 |
| API | Spring Web MVC, Validation, Actuator |
| Security | Spring Security, OAuth2 Resource Server + Client, JWT (built into Spring Security) |
| Data | Spring Data JPA, PostgreSQL 17, Flyway |
| Cache / blacklist | Spring Cache + Redis 7 |
| Docs | Springdoc OpenAPI (`dev` only; off on `prod`) |
| Mail | Spring Mail + Thymeleaf |
| Codegen / style | Lombok, MapStruct, Spotless (Google) |
| Tests | JUnit 5, H2, Spring Security Test, Testcontainers (PostgreSQL) |

---

## Project structure

```text
java-template/
├── AGENTS.md / CLAUDE.md   # AI entrypoints → .agents/
├── .agents/                # canonical agent rules + skills
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── pom.xml
├── mvnw / mvnw.cmd
└── src
    ├── main
    │   ├── java/com/goldenowl/springboottemplate
    │   │   ├── app/       # config, exceptions, shared utils
    │   │   ├── auth/      # login, JWT, OAuth2, security
    │   │   ├── user/      # profile, roles + permissions
    │   │   ├── article/   # sample CRUD + cache
    │   │   └── email/     # mail + Thymeleaf templates
    │   └── resources
    │       ├── application.yml
    │       ├── application-dev.yml
    │       ├── application-prod.yml
    │       ├── db/migration/
    │       └── templates/email/
    └── test
        ├── java/...
        └── resources/application-test.yml
```

---

## Prerequisites

- **Java 21+**
- **Docker** (recommended for PostgreSQL + Redis), or local PostgreSQL 17 + Redis 7
- Maven Wrapper is included (`./mvnw`) — no global Maven required

---

## Quick start (local)

### 1. Clone and env

```bash
cp .env.example .env
```

Spring Boot does **not** load `.env` for `./mvnw`. Compose does. For local Maven runs, either:

- rely on `application.yml` defaults (`localhost:5460` / Redis `localhost:6379`), or
- export the vars yourself.

For **Docker Compose `app-api`**, keep compose service hostnames in `.env` (see `.env.example`).

| Variable | Notes |
|----------|--------|
| `JWT_SECRET_KEY` | ≥ 32 chars (HS256). **Required** on every profile except `dev`; the sample key is refused there. Generate: `openssl rand -base64 48` |
| `DATABASE_*` / `REDIS_*` | Compose vs localhost — see `.env.example`. `REDIS_PASSWORD` / `REDIS_SSL_ENABLED` for a Redis with AUTH / TLS |
| `GOOGLE_CLIENT_*` / `MAIL_*` | Only for Google login and mails. Keep the `GOOGLE_CLIENT_*` placeholders if you do not use it: blank stops startup |
| `OAUTH2_REDIRECT_URI` | Frontend page that receives `?code=` / `?error=` after Google login. **Required** on `prod` and in Compose (no fallback; unset fails startup). Default for local `./mvnw`: `http://localhost:3000/oauth2/callback` |
| `TRUSTED_PROXIES` | Java regex of proxy IPs whose `X-Forwarded-For` is trusted. Default: loopback only. Set to your LB / ingress addresses, or rate limiting sees the proxy IP |
| `SENTRY_DSN` | Optional. Turns on Sentry error tracking. `SENTRY_ENVIRONMENT` overrides the environment name (default: `dev` / `prod`) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated browser origins. Local default: `localhost:3000`, `localhost:5173`. Empty on `prod` unless set |

Seed user **`admin` / `admin123`** exists on profile **`dev` only** (`db/seed/dev/R__dev_admin.sql`). On every other profile `V9__disable_default_admin.sql` soft-deletes it while it still has the default password. To get an admin elsewhere, sign up a user, then grant the role:

```sql
INSERT INTO GO_USER_ROLES (user_id, role_id)
SELECT id, 'role-1' FROM GO_USER WHERE username = '<your-user>' AND deleted IS NOT TRUE;
```

### 2. Start PostgreSQL & Redis

```bash
docker compose up -d app-postgres-db app-redis
```

### 3. Run the API

```bash
# uses spring.profiles.default=dev
./mvnw spring-boot:run

# production-like: export every variable marked "no defaults on profile=prod" in .env.example first
export JWT_SECRET_KEY="$(openssl rand -base64 48)"
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod
```

| Endpoint | URL |
|----------|-----|
| API | http://localhost:8160 |
| Health | http://localhost:8161/actuator/health (management port, internal only) |
| Metrics | http://localhost:8161/actuator/prometheus |
| Swagger | http://localhost:8160/swagger-ui.html (`dev` only; off everywhere else) |
| Google OAuth | http://localhost:8160/oauth2/authorization/google |

Google Cloud redirect URI: `http://localhost:8160/login/oauth2/code/google`.

Google login flow (tokens never appear in the browser redirect):

1. Frontend navigates to `/oauth2/authorization/google`.
2. After Google, the API redirects to `OAUTH2_REDIRECT_URI?code=<one-time code>` (or `?error=oauth2_failed` / `?error=server_error`).
3. Frontend calls `POST /api/v1/auth/oauth2/token` with `{"code":"..."}` within 60 s and gets the same JSON as `/login`. Each code works once (Redis `GETDEL`).

**Refreshing tokens (frontend):** call `POST /api/v1/auth/refresh-token` once at a time per session (single-flight; queue other requests until it returns). Sending an already-used refresh token is treated as theft and logs the session out everywhere. A session ends 30 days after login (`goldenowl.jwt.session-max-age`); then the user logs in again. On any `401` from this endpoint, including while Redis is down, send the user to the login page.

Actuator listens on **`MANAGEMENT_PORT` (default 8161)**, separate from the API, and every endpoint there is unauthenticated: keep that port off the public load balancer (Compose only `expose`s it). If you set `MANAGEMENT_PORT` equal to the API port, everything under `/actuator/**` except health needs role `ADMIN`.

Mail and Redis health indicators are **disabled** so dummy SMTP / Redis downtime does not mark the app unhealthy. Profile `dev` exposes actuator `health`, `info`, `metrics`, `prometheus` only (not heapdump/env).

Status codes: `201` for a create, `204` for anything without a body (update, delete, logout, verification), `200` otherwise. A bad, expired or revoked token is always `401`: log in again.

Every error body (MVC, security 401/403, filters) is the same JSON: `{ status, message, path, requestId, errors? }`. Unauthenticated calls get `401` JSON, browsers included (no redirect to Google; the frontend starts OAuth2 itself).

Every response carries `X-Request-Id` (the caller's, if it is 1–64 chars of `[A-Za-z0-9._-]`, else a new UUID). It is in the MDC as `requestId`: a `[id]` prefix in dev logs, a JSON field in `prod` (ECS) logs.

### 4. Smoke test

Login JSON uses `token` (access) and `refreshToken`. The `admin` login below needs profile `dev`.

```bash
LOGIN=$(curl -s -X POST http://localhost:8160/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}')

TOKEN=$(printf '%s' "$LOGIN" | python3 -c "import json,sys; print(json.load(sys.stdin)['token'])")
REFRESH=$(printf '%s' "$LOGIN" | python3 -c "import json,sys; print(json.load(sys.stdin)['refreshToken'])")

# Page JSON: { content: [...], page: { size, number, totalElements, totalPages } }; size ≤ 100,
# sort only on whitelisted fields (articles: createdAt, title).
curl -s 'http://localhost:8160/api/v1/articles?page=0&size=10' \
  -H "Authorization: Bearer $TOKEN"

curl -s -X POST http://localhost:8160/api/v1/auth/refresh-token \
  -H 'Content-Type: application/json' \
  -d "{\"refreshToken\":\"$REFRESH\"}"
```

---

## Docker Compose (full stack)

```bash
cp .env.example .env
# Set JWT_SECRET_KEY (openssl rand -base64 48); the app does not start without it.
# Ensure DATABASE_URL / REDIS_HOST use compose service names (app-postgres-db, app-redis)

docker compose up --build

# optional local debugging profile
SPRING_PROFILES_ACTIVE=dev docker compose up --build
```

Default Compose profile for `app-api` is **`prod`**. API is published on **8160**; actuator **8161** stays inside the compose network.

**Use separate databases for `dev` and `prod`.** Profile `dev` (including `./mvnw spring-boot:run`) applies an extra Flyway seed, so starting `prod` on the same database stops with `Detected applied migration not resolved locally: dev admin`. Do not work around it with `flyway repair`: that database still has `admin` / `admin123` active. Point `DATABASE_URL` at another database, or start over with `docker compose down -v`, which **deletes all PostgreSQL and Redis data**.

The image extracts the Boot jar into layers (dependencies first), so code-only changes rebuild one small layer. `JAVA_OPTS` defaults to `-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError`. CDS is not enabled: its training run starts the context, which needs PostgreSQL at image build time.

---

## Build, format, and tests

Spotless (Google Java Format) is bound to Maven **`validate`**, so local `./mvnw test` / `package` / `verify` fail if Java is not formatted. Scope: `src/main/java` and `src/test/java`.

```bash
./mvnw spotless:apply          # rewrite sources
./mvnw spotless:check          # check only
./mvnw test                    # local iterate (includes Spotless)
./mvnw test -Dtest=AuthServiceImplTest,TokenBlacklistServiceImplTest
./mvnw verify                  # tests + Boot jar
./mvnw -DskipTests package     # jar only
```

The `test` profile uses H2 (Flyway off), `spring.cache.type=simple`, Redis autoconfig excluded, and in-memory blacklist / rate limit / OAuth2 code services. No PostgreSQL or Redis required.

`FlywayMigrationTest` and `RedisServicesIntegrationTest` are the exceptions: they run against PostgreSQL 17 / Redis 7 via Testcontainers (migrations + Hibernate `validate`; Lua scripts, SET NX, GETDEL). They need Docker and are **skipped** when Docker is unavailable (CI on `ubuntu-latest` has it).

`ArchitectureTest` (ArchUnit) enforces the package-by-feature rules. `verify` also fails below **85% line / 70% branch** coverage (JaCoCo; HTML report at `target/site/jacoco/index.html`).

CI: `./mvnw -B spotless:check`, then `./mvnw -B verify -Dspotless.check.skip=true`; a second job builds the Docker image and checks that its entrypoint starts the app. Dependabot opens weekly PRs for Maven, GitHub Actions and the Docker base images.

---

## Profiles

| Profile | Behavior |
|---------|----------|
| `dev` | Default for local (`spring.profiles.default=dev`). `show-sql`, `com.goldenowl` DEBUG, Swagger on, actuator `health,info,metrics,prometheus` |
| `prod` | Default in the Docker image. Swagger off, `JWT_SECRET_KEY` required, HTTPS-only session cookie, ECS JSON logs, actuator `health,prometheus`, CORS empty unless `CORS_ALLOWED_ORIGINS` is set (Compose default) |
| `test` | Maven tests only: H2 + in-memory cache/blacklist |

---

## AI agents

Canonical rules and skills: [`.agents/`](.agents/). Entrypoints: [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md). Cursor uses thin stubs under [`.cursor/`](.cursor/) that point at `.agents/` (no symlinks).
