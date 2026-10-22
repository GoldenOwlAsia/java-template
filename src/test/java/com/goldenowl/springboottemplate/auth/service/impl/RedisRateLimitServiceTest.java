package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class RedisRateLimitServiceTest {

  private static final String KEY = "auth:ratelimit:login:bob:1.2.3.4";

  @Mock private StringRedisTemplate stringRedisTemplate;

  @Mock private ValueOperations<String, String> valueOperations;

  @InjectMocks private RedisRateLimitService rateLimitService;

  @Test
  void blockedFor_returnsRemainingTtlWhenLimitReached() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.get(KEY)).thenReturn("5");
    when(stringRedisTemplate.getExpire(KEY, TimeUnit.SECONDS)).thenReturn(42L);

    assertEquals(
        Optional.of(Duration.ofSeconds(42)), rateLimitService.blockedFor("login:bob:1.2.3.4", 5));
  }

  @Test
  void blockedFor_isEmptyBelowLimit() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.get(KEY)).thenReturn("4");

    assertTrue(rateLimitService.blockedFor("login:bob:1.2.3.4", 5).isEmpty());
  }

  @Test
  void blockedFor_failsOpenWhenRedisIsDown() {
    when(stringRedisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("down"));

    assertTrue(rateLimitService.blockedFor("login:bob:1.2.3.4", 5).isEmpty());
  }

  @Test
  void recordHit_startsWindowWithSetNxThenIncrements() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.increment(KEY)).thenReturn(2L);

    rateLimitService.recordHit("login:bob:1.2.3.4", Duration.ofMinutes(15));

    verify(valueOperations).setIfAbsent(KEY, "0", Duration.ofMinutes(15));
    verify(stringRedisTemplate, never()).expire(anyString(), any(Duration.class));
  }

  @Test
  void recordHit_restoresTtlWhenIncrRecreatedKey() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.increment(KEY)).thenReturn(1L);

    rateLimitService.recordHit("login:bob:1.2.3.4", Duration.ofMinutes(15));

    verify(stringRedisTemplate).expire(KEY, Duration.ofMinutes(15));
  }
}
