# CLAUDE.md

Instructions for **Claude Code**.

## Source of truth

Follow **`.agents/`** only (full rules + skills):

1. [AGENTS.md](AGENTS.md)  
2. [`.agents/README.md`](.agents/README.md)  
3. Open the matching file under **`.agents/rules/`** or **`.agents/skills/`**

Ignore `.cursor/` and `.claude/skills/` stubs for content — those exist for tool discovery and point back here.

Always-on rules (imported into context):

@.agents/rules/project.mdc
@.agents/rules/architecture.mdc

`.claude/settings.json`: allows only `./mvnw spotless:apply`, `spotless:check`, `test`, `test -Dtest=…` and `verify` (exactly as written, no extra arguments; any other Maven command asks first), denies reading `.env`, and a PostToolUse hook runs `spotless:apply` on each edited `.java` file.

| When working on… | Open |
|------------------|------|
| Always (imported above) | `.agents/rules/project.mdc`, `.agents/rules/architecture.mdc` |
| Java / MapStruct | `.agents/rules/java-spring.mdc` |
| Feature scaffold | `.agents/skills/add-feature/SKILL.md` |
| Flyway / schema | `.agents/skills/add-flyway-migration/SKILL.md` |
| Mail template | `.agents/skills/add-mail-handler/SKILL.md` |
| Refactor | `.agents/skills/refactor-code/SKILL.md` |
| Auth / Redis / JWT | `.agents/rules/auth-redis.mdc` |
| Controllers | `.agents/rules/api-controllers.mdc` |
| Exceptions | `.agents/rules/exceptions.mdc` |
| Entities / migrations | `.agents/rules/data-flyway.mdc` |
| Logging | `.agents/rules/logging.mdc` |
| Email package | `.agents/rules/email.mdc` |
| Tests | `.agents/rules/tests.mdc` |
| Docker / env | `.agents/rules/docker-env.mdc` |

## Workflow

- Use `./mvnw` (wrapper).
- After Java changes: `./mvnw spotless:apply`, then smallest `./mvnw test -Dtest=…`. CI uses `./mvnw verify`.
- New CRUD feature → `.agents/skills/add-feature/SKILL.md` (clone `article`).
- Refactor / align conventions → `.agents/skills/refactor-code/SKILL.md`.
- Prefer editing only the touched feature package.

## Do not regress

- Blacklist: `StringRedisTemplate` + `jti` + SET NX refresh consume; refresh reuse revokes the `fid` family  
- Verification tokens: store only `SecureTokenUtils.sha256Hex`, never the raw token  
- Rate limit: count first (`RateLimitService#hit`), never check-then-record  
- No Redisson unless asked  
- Redis/mail health stay disabled; fail-open if Redis is down, except token refresh and the OAuth2 login code (fail-closed)  
- No committing `.env` / secrets  
