package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.service.RateLimitService;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@Profile("!" + ProfileConstant.TEST)
@RequiredArgsConstructor
@Slf4j
class RedisRateLimitService implements RateLimitService {

  private static final String KEY_PREFIX = "auth:ratelimit:";

  private final StringRedisTemplate stringRedisTemplate;

  @Override
  public Optional<Duration> blockedFor(String key, int limit) {
    String redisKey = KEY_PREFIX + key;
    try {
      String hits = stringRedisTemplate.opsForValue().get(redisKey);
      if (hits == null || Long.parseLong(hits) < limit) {
        return Optional.empty();
      }
      Long ttlSeconds = stringRedisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
      return Optional.of(Duration.ofSeconds(ttlSeconds != null && ttlSeconds > 0 ? ttlSeconds : 1));
    } catch (Exception ex) {
      log.warn("Redis unavailable; skip rate limit check for {}: {}", key, ex.getMessage());
      return Optional.empty();
    }
  }

  @Override
  public void recordHit(String key, Duration window) {
    String redisKey = KEY_PREFIX + key;
    try {
      // SET NX with TTL first so the counter never lives without an expiry.
      stringRedisTemplate.opsForValue().setIfAbsent(redisKey, "0", window);
      Long hits = stringRedisTemplate.opsForValue().increment(redisKey);
      if (hits != null && hits == 1L) {
        // Key expired between SET NX and INCR; INCR recreated it without a TTL.
        stringRedisTemplate.expire(redisKey, window);
      }
    } catch (Exception ex) {
      log.warn("Redis unavailable; skip rate limit hit for {}: {}", key, ex.getMessage());
    }
  }

  @Override
  public void reset(String key) {
    try {
      stringRedisTemplate.delete(KEY_PREFIX + key);
    } catch (Exception ex) {
      log.warn("Redis unavailable; skip rate limit reset for {}: {}", key, ex.getMessage());
    }
  }
}
