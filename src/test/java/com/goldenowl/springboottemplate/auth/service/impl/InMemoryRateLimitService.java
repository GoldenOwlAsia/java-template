package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.service.RateLimitService;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Test-profile stand-in for {@link RedisRateLimitService}; windows never expire. */
@Service
@Profile(ProfileConstant.TEST)
class InMemoryRateLimitService implements RateLimitService {

  private final Map<String, AtomicLong> hits = new ConcurrentHashMap<>();

  private final Map<String, Duration> windows = new ConcurrentHashMap<>();

  @Override
  public long hit(String key, Duration window) {
    windows.putIfAbsent(key, window);
    return hits.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
  }

  @Override
  public Duration retryAfter(String key) {
    return windows.getOrDefault(key, Duration.ofSeconds(1));
  }

  @Override
  public void release(String key) {
    AtomicLong count = hits.get(key);
    if (count != null) {
      count.updateAndGet(n -> Math.max(0, n - 1));
    }
  }

  @Override
  public void reset(String key) {
    hits.remove(key);
    windows.remove(key);
  }
}
