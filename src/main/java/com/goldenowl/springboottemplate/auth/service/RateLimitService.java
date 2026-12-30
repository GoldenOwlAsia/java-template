package com.goldenowl.springboottemplate.auth.service;

import java.time.Duration;

/**
 * Fixed-window hit counters keyed by caller-chosen strings. Policy lives in AuthRateLimiter.
 *
 * <p>Count first, then compare ({@link #hit}): a separate "is it blocked?" read would let N
 * parallel requests all pass before any of them is counted.
 */
public interface RateLimitService {

  /**
   * Atomically counts one hit and returns the total in the current window; the first hit opens a
   * window of {@code window}. Returns 0 when the store is unavailable, so callers fail open.
   */
  long hit(String key, Duration window);

  /** Time until the current window of {@code key} closes (at least one second). */
  Duration retryAfter(String key);

  /** Takes back one hit. Never goes below zero and never opens a window. */
  void release(String key);

  void reset(String key);
}
