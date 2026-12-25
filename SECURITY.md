# Security notes

This repo is a **starter**, not a hardened production deployment. Clone it, then change secrets before any shared or production environment.

## Report a vulnerability

Email the maintainers listed in `pom.xml`. Do not file a public GitHub issue for exploitable bugs.

## Change before any real deploy

| Item | Why |
|------|-----|
| Seed `admin` / `admin123` | Active on profile `dev` only. `V9` soft-deletes it elsewhere while the password is still the default. Never add `db/seed/dev` to non-dev Flyway locations. |
| `JWT_SECRET_KEY` | HS256, ≥ 32 characters, one per environment (`openssl rand -base64 48`). **Required** on every profile except `dev`; startup fails if it is missing or still the public sample key. |
| `DATABASE_PASSWORD` / Redis | Compose defaults are demo-only. Both ports are published on `127.0.0.1` only, because the Compose Redis has **no AUTH**. On a real host use a private Redis with `REDIS_PASSWORD` and `REDIS_SSL_ENABLED=true`. |
| `GOOGLE_CLIENT_*` / `MAIL_*` | Placeholders. Google login and mails do not work until set. |
| `OAUTH2_REDIRECT_URI` | Must be your own frontend. Required on `prod`. |
| `TRUSTED_PROXIES` | Regex of the proxies allowed to set `X-Forwarded-For`. Default loopback only; too broad and clients spoof their IP to dodge rate limits. |
| `MANAGEMENT_PORT` | Actuator (health, prometheus) is unauthenticated on this port (default 8161). Never publish it through the load balancer or ingress. |
| `CORS_ALLOWED_ORIGINS` | Local defaults are `localhost:3000` and `localhost:5173`. Prod is **empty** unless you set the env var. |

## OWASP Top 10 (2025)

| Risk | What the template does | Left to you |
|------|------------------------|-------------|
| A01 Broken access control | Every route needs a login unless listed in `SecurityConfig`; `@PreAuthorize` per endpoint; ownership checks; sort whitelist | Ownership checks for each new feature |
| A02 Security misconfiguration | Safe values in `application.yml`, risky ones only in `application-dev.yml`; the image runs `prod`; Swagger off outside `dev`; actuator on its own port | TLS, and a request body size limit at the proxy |
| A03 Supply chain | Dependabot (weekly) for Maven, Actions and Docker | Turn on Dependabot alerts in the GitHub settings; merge patch updates promptly |
| A04 Cryptography | BCrypt, HS256 with a checked key, 256-bit random one-time tokens stored as SHA-256 | Rotate `JWT_SECRET_KEY` if it leaks (logs everybody out) |
| A05 Injection | JPA parameters only, escaped mail templates, bean validation with maximum lengths | |
| A06 Insecure design | Rate limits on login, sign-up and verification mails; PKCE and one-time codes for Google login | A general API rate limit at the gateway |
| A07 Authentication | Short access tokens, rotating refresh tokens with reuse detection, 30-day session cap, same answer for unknown user and wrong password | MFA, breached-password check, password reset |
| A08 Integrity | Only signed tokens are accepted; cached JSON may only become our own or `java.util` classes | |
| A09 Logging and alerting | Request id everywhere, no secrets or request values in error logs, Sentry | Alert rules in Sentry / Prometheus |
| A10 Exceptional conditions | One error format, no internals in 5xx answers; refresh fails closed when Redis is down | Keep Redis highly available: without it nobody can refresh, and Google login stops (below) |

## Intentional template behaviour

- If Redis is down the app keeps running: rate limits, cache and the access token blacklist **fail open**, refreshing tokens and Google login **fail closed**. While Redis is down:
  - logout does not revoke tokens, and a blacklisted access token is accepted until it expires (≤ 15 min);
  - `POST /api/v1/auth/refresh-token` returns **401**, because a copied token could otherwise be replayed for days. Users log in again when their access token expires (≤ 15 min). The session is not revoked, so an unused refresh token works again once Redis is back;
  - Google login does not work (the one-time code needs Redis): the frontend gets `?error=server_error`. Users without a password have to wait;
  - login / sign-up / verification-resend rate limits are off.
- Actuator Redis/mail health is **off** so dummy SMTP / Redis downtime does not mark the app unhealthy.
- Profile `dev` exposes `health,info,metrics,prometheus` only (not heapdump/env).
- `GET /api/v1/users/{username}` is self or `ADMIN`.
- Article update/delete need the permission **and** authorship (or `ADMIN`): `@articleAccess.isAuthor(...)` in `@PreAuthorize`. Non-authors get 403 even for unknown ids.
- CORS does not allow credentials: auth is the `Authorization: Bearer` header, never a cookie.
- `X-Request-Id` from clients is echoed only if it matches `[A-Za-z0-9._-]{1,64}` (no log injection); otherwise a UUID replaces it.
- With `SENTRY_DSN` set, `ERROR` logs go to Sentry, a third party. `SentryEventScrubber` removes the request URL, query and log arguments; breadcrumbs, cookies and the `Authorization` header are not sent. Exception messages and stack traces are sent as they are, so never put secrets or personal data in an exception message.
- CSRF is off, so sessions never authenticate API calls (`RequestAttributeSecurityContextRepository`). The session exists only for the OAuth2 handshake and is invalidated once the JWT is issued.
- Refresh tokens rotate within a session (`fid`). Presenting an already-used refresh token revokes the **whole session**: every refresh and access token from that login stops working, for the thief and the owner alike. Logout does the same. A session never lasts past `goldenowl.jwt.session-max-age` (default 30 days) from login, however often it is refreshed.
- Verification tokens are 256-bit random and stored only as SHA-256; the raw token exists only in the mail. Resending always issues a new token (the old link stops working).
- Rate limits count the attempt first (atomic Lua `INCR`), then compare, so parallel requests cannot slip past the limit. A successful login gives its attempt back, and an attempt rejected for one user does not count against the IP limit shared with others.
- Login runs one bcrypt check even for unknown usernames, so response time does not reveal which usernames exist. Bad credentials → **401**.
- Paging endpoints whitelist `sort` fields (`PageableUtils.requireSortableBy`), so clients cannot sort by hidden columns such as `author.password`.
- `/api/v1/auth/**` ignores the `Authorization` header for authentication, so an expired access token never blocks login, refresh or logout.
- `POST /api/v1/auth/refresh-user-verification` does not reveal whether the username exists.
- An access token stays valid until it expires (≤ 15 min) after its user is deleted or loses a role; refreshing stops at once for a deleted user.
- Login failures are limited per username **and** IP, plus per IP. An attacker with many IPs is not slowed down per account, because a per-account lock would let anyone lock a user out.
- Passwords: 8-64 printable ASCII characters with a letter and a digit.
- Signup still returns **409** if username/email is taken (REST conflict). Treat that as enumeration if the API is public.

## JWT

Access and refresh tokens carry `jti` and `fid` (session). Logout blacklists the access `jti` and revokes the session. Refresh consume is Redis `SET NX`; reuse revokes the session. Do not move the blacklist onto Spring `CacheManager`.
