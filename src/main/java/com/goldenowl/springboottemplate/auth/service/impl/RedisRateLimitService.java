package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.service.RateLimitService;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

@Service
@Profile("!" + ProfileConstant.TEST)
@RequiredArgsConstructor
@Slf4j
class RedisRateLimitService implements RateLimitService {

  private static final String KEY_PREFIX = "auth:ratelimit:";

  /** INCR and start the window in one step, so no counter ever lives without a TTL. */
  static final RedisScript<Long> HIT_SCRIPT =
      RedisScript.of(
          """
          local hits = redis.call('INCR', KEYS[1])
          if redis.call('PTTL', KEYS[1]) < 0 then
            redis.call('PEXPIRE', KEYS[1], ARGV[1])
          end
          return hits
          """,
          Long.class);

  /** DECR only an open window above zero; a plain DECR on an expired key would create -1. */
  static final RedisScript<Long> RELEASE_SCRIPT =
      RedisScript.of(
          """
          local hits = tonumber(redis.call('GET', KEYS[1]) or '0')
          if hits > 0 then
            return redis.call('DECR', KEYS[1])
          end
          return 0
          """,
          Long.class);

  private final StringRedisTemplate stringRedisTemplate;

  @Override
  public long hit(String key, Duration window) {
    try {
      Long hits =
          stringRedisTemplate.execute(
              HIT_SCRIPT, List.of(KEY_PREFIX + key), String.valueOf(window.toMillis()));
      return hits != null ? hits : 0;
    } catch (Exception ex) {
      log.warn("Redis unavailable; skip rate limit for {}: {}", key, ex.getMessage());
      return 0;
    }
  }

  @Override
  public Duration retryAfter(String key) {
    try {
      Long seconds = stringRedisTemplate.getExpire(KEY_PREFIX + key, TimeUnit.SECONDS);
      return Duration.ofSeconds(seconds != null && seconds > 0 ? seconds : 1);
    } catch (Exception ex) {
      log.warn("Redis unavailable; default Retry-After for {}: {}", key, ex.getMessage());
      return Duration.ofSeconds(1);
    }
  }

  @Override
  public void release(String key) {
    try {
      stringRedisTemplate.execute(RELEASE_SCRIPT, List.of(KEY_PREFIX + key));
    } catch (Exception ex) {
      log.warn("Redis unavailable; skip rate limit release for {}: {}", key, ex.getMessage());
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
