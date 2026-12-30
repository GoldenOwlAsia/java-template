package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

/** Wiring only; the Lua scripts run against real Redis in RedisServicesIntegrationTest. */
@ExtendWith(MockitoExtension.class)
class RedisRateLimitServiceTest {

  private static final String KEY = "auth:ratelimit:login:bob:1.2.3.4";

  @Mock private StringRedisTemplate stringRedisTemplate;

  @InjectMocks private RedisRateLimitService rateLimitService;

  @Test
  void hit_runsScriptWithWindowInMillis() {
    when(stringRedisTemplate.execute(
            RedisRateLimitService.HIT_SCRIPT, List.of(KEY), String.valueOf(900_000L)))
        .thenReturn(3L);

    assertEquals(3L, rateLimitService.hit("login:bob:1.2.3.4", Duration.ofMinutes(15)));
  }

  @Test
  void hit_failsOpenWhenRedisIsDown() {
    when(stringRedisTemplate.execute(
            eq(RedisRateLimitService.HIT_SCRIPT), anyList(), any(Object[].class)))
        .thenThrow(new RedisConnectionFailureException("down"));

    assertEquals(0L, rateLimitService.hit("login:bob:1.2.3.4", Duration.ofMinutes(15)));
  }

  @Test
  void retryAfter_isRemainingTtlWithOneSecondFloor() {
    when(stringRedisTemplate.getExpire(KEY, TimeUnit.SECONDS)).thenReturn(42L, -1L);

    assertEquals(Duration.ofSeconds(42), rateLimitService.retryAfter("login:bob:1.2.3.4"));
    assertEquals(Duration.ofSeconds(1), rateLimitService.retryAfter("login:bob:1.2.3.4"));
  }

  @Test
  void release_runsReleaseScript() {
    rateLimitService.release("login:bob:1.2.3.4");

    verify(stringRedisTemplate).execute(RedisRateLimitService.RELEASE_SCRIPT, List.of(KEY));
  }
}
