package com.goldenowl.springboottemplate.auth.service;

import java.time.Duration;
import java.util.Optional;

/** Fixed-window hit counter keyed by caller-chosen strings. Policy lives in AuthRateLimiter. */
public interface RateLimitService {

  /** Remaining block time once {@code key} has at least {@code limit} hits, otherwise empty. */
  Optional<Duration> blockedFor(String key, int limit);

  /** Counts one hit; the first hit starts a window of {@code window}. */
  void recordHit(String key, Duration window);

  void reset(String key);
}
