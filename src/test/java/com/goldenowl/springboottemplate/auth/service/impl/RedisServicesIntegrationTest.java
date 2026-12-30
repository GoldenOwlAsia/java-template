package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * The Redis services against real Redis: Lua scripts, SET NX and GETDEL cannot be proven with
 * mocks. Needs Docker; skipped without it (CI on ubuntu-latest has it).
 */
@Testcontainers(disabledWithoutDocker = true)
class RedisServicesIntegrationTest {

  private static final Duration WINDOW = Duration.ofMinutes(15);

  @Container
  static final GenericContainer<?> REDIS =
      new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

  private static LettuceConnectionFactory connectionFactory;

  private static StringRedisTemplate redis;

  @BeforeAll
  static void connect() {
    connectionFactory =
        new LettuceConnectionFactory(
            new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
    connectionFactory.afterPropertiesSet();
    redis = new StringRedisTemplate(connectionFactory);
  }

  @AfterAll
  static void disconnect() {
    connectionFactory.destroy();
  }

  @BeforeEach
  void flush() {
    try (RedisConnection connection = connectionFactory.getConnection()) {
      connection.serverCommands().flushAll();
    }
  }

  @Test
  void rateLimit_hitCountsAndOpensWindowOnce() {
    RedisRateLimitService limiter = new RedisRateLimitService(redis);

    assertEquals(1, limiter.hit("k", WINDOW));
    assertEquals(2, limiter.hit("k", WINDOW));
    assertEquals(3, limiter.hit("k", WINDOW));

    long ttl = redis.getExpire("auth:ratelimit:k", TimeUnit.SECONDS);
    assertTrue(ttl > 0 && ttl <= WINDOW.toSeconds(), "ttl=" + ttl);
  }

  @Test
  void rateLimit_hitRestoresMissingTtl() {
    redis.opsForValue().set("auth:ratelimit:k", "5");

    assertEquals(6, new RedisRateLimitService(redis).hit("k", WINDOW));
    assertTrue(redis.getExpire("auth:ratelimit:k", TimeUnit.SECONDS) > 0);
  }

  @Test
  void rateLimit_releaseNeverGoesNegativeOrCreatesKey() {
    RedisRateLimitService limiter = new RedisRateLimitService(redis);

    limiter.release("missing");
    assertFalse(redis.hasKey("auth:ratelimit:missing"));

    limiter.hit("k", WINDOW);
    limiter.release("k");
    limiter.release("k");
    assertEquals("0", redis.opsForValue().get("auth:ratelimit:k"));
    assertTrue(redis.getExpire("auth:ratelimit:k", TimeUnit.SECONDS) > 0);
  }

  @Test
  void blacklist_refreshTokenIsConsumedOnce() {
    TokenBlacklistServiceImpl blacklist = new TokenBlacklistServiceImpl(redis, Clock.systemUTC());
    TokenClaims refresh =
        new TokenClaims(
            "jti-1", "alice", JwtClaimConstant.REFRESH_TOKEN, Instant.now().plusSeconds(60));

    assertTrue(blacklist.tryConsumeRefreshToken(refresh));
    assertFalse(blacklist.tryConsumeRefreshToken(refresh));
  }

  @Test
  void blacklist_revokedFamilyBlocksAccessTokensInOneCheck() {
    TokenBlacklistServiceImpl blacklist = new TokenBlacklistServiceImpl(redis, Clock.systemUTC());
    TokenClaims access =
        new TokenClaims(
            "jti-2",
            "alice",
            JwtClaimConstant.ACCESS_TOKEN,
            Instant.now().plusSeconds(60),
            "family-1",
            null);

    assertFalse(blacklist.isAccessTokenBlacklisted(access));
    blacklist.revokeFamily("family-1", Duration.ofMinutes(5));

    assertTrue(blacklist.isFamilyRevoked("family-1"));
    assertTrue(blacklist.isAccessTokenBlacklisted(access));
    long ttl = redis.getExpire("auth:blacklist:family:family-1", TimeUnit.SECONDS);
    assertTrue(ttl > 0 && ttl <= 300, "ttl=" + ttl);
  }

  /** Access tokens keep working without Redis; refreshing does not. */
  @Test
  void blacklist_unreachableRedisAcceptsAccessButRefusesRefresh() {
    LettuceConnectionFactory nowhere =
        new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 1));
    nowhere.afterPropertiesSet();
    nowhere.start();
    try {
      TokenBlacklistServiceImpl blacklist =
          new TokenBlacklistServiceImpl(new StringRedisTemplate(nowhere), Clock.systemUTC());
      Instant expiry = Instant.now().plusSeconds(60);
      TokenClaims access =
          new TokenClaims("jti-1", "alice", JwtClaimConstant.ACCESS_TOKEN, expiry, "fid-1", null);
      TokenClaims refresh =
          new TokenClaims("jti-2", "alice", JwtClaimConstant.REFRESH_TOKEN, expiry, "fid-1", null);

      assertFalse(blacklist.isAccessTokenBlacklisted(access));
      assertThrows(InvalidTokenException.class, () -> blacklist.isFamilyRevoked("fid-1"));
      assertThrows(InvalidTokenException.class, () -> blacklist.tryConsumeRefreshToken(refresh));
    } finally {
      nowhere.destroy();
    }
  }

  @Test
  void oauth2Code_isSingleUse() {
    OAuth2Properties properties = new OAuth2Properties();
    properties.setRedirectUri("http://localhost:3000/oauth2/callback");
    RedisOAuth2LoginCodeService codes = new RedisOAuth2LoginCodeService(redis, properties);

    String code = codes.issue("alice");

    assertEquals(Optional.of("alice"), codes.consume(code));
    assertEquals(Optional.empty(), codes.consume(code));
  }
}
