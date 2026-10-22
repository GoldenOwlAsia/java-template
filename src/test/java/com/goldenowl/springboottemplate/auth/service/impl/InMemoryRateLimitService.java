package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.service.RateLimitService;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Test-profile stand-in for {@link RedisRateLimitService}; windows never expire. */
@Service
@Profile(ProfileConstant.TEST)
class InMemoryRateLimitService implements RateLimitService {

  private final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();

  private final Map<String, Duration> windows = new ConcurrentHashMap<>();

  @Override
  public Optional<Duration> blockedFor(String key, int limit) {
    AtomicInteger count = hits.get(key);
    return count != null && count.get() >= limit ? Optional.of(windows.get(key)) : Optional.empty();
  }

  @Override
  public void recordHit(String key, Duration window) {
    windows.putIfAbsent(key, window);
    hits.computeIfAbsent(key, k -> new AtomicInteger()).incrementAndGet();
  }

  @Override
  public void reset(String key) {
    hits.remove(key);
    windows.remove(key);
  }
}
