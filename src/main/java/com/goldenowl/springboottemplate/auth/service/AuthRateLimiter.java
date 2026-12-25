package com.goldenowl.springboottemplate.auth.service;

import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import com.goldenowl.springboottemplate.app.utils.NormalizeUtils;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Rate-limit policy for public auth endpoints.
 *
 * <p>Login limits failures, keyed by username+IP so an attacker elsewhere cannot lock a user out,
 * plus a per-IP cap against credential stuffing. Tune limits here.
 *
 * <p>A concrete {@code @Component} on purpose: it is policy over {@link RateLimitService}, which is
 * the swappable part (Redis vs in-memory).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AuthRateLimiter {

  private static final Limit LOGIN_FAILURES_PER_USER_IP = new Limit(5, Duration.ofMinutes(15));

  private static final Limit LOGIN_FAILURES_PER_IP = new Limit(20, Duration.ofMinutes(15));

  private static final Limit VERIFICATION_RESENDS_PER_USER = new Limit(3, Duration.ofHours(1));

  private static final Limit VERIFICATION_RESENDS_PER_IP = new Limit(10, Duration.ofHours(1));

  private static final Limit SIGNUPS_PER_IP = new Limit(10, Duration.ofHours(1));

  // Bucket keys; RateLimitService adds the auth:ratelimit: namespace.
  private static final String LOGIN_USER_IP_PREFIX = "login:";

  private static final String LOGIN_IP_PREFIX = "login-ip:";

  private static final String VERIFY_RESEND_USER_PREFIX = "verify-resend:";

  private static final String VERIFY_RESEND_IP_PREFIX = "verify-resend-ip:";

  private static final String SIGNUP_IP_PREFIX = "signup-ip:";

  private final RateLimitService rateLimitService;

  /**
   * Counts the attempt before the password is checked, so parallel guesses cannot all slip under
   * the limit. {@link #recordLoginSuccess} gives a good attempt back; failures stay counted.
   */
  public void acquireLogin(String username, String clientIp) {
    acquire(
        "Too many failed login attempts, try again later",
        new Bucket(loginUserIpKey(username, clientIp), LOGIN_FAILURES_PER_USER_IP),
        new Bucket(loginIpKey(clientIp), LOGIN_FAILURES_PER_IP));
  }

  public void recordLoginSuccess(String username, String clientIp) {
    rateLimitService.reset(loginUserIpKey(username, clientIp));
    // Release, not reset: one good login must not wipe other users' failures from this IP.
    rateLimitService.release(loginIpKey(clientIp));
  }

  public void acquireVerificationResend(String username, String clientIp) {
    acquire(
        "Too many verification requests, try again later",
        new Bucket(VERIFY_RESEND_USER_PREFIX + normalize(username), VERIFICATION_RESENDS_PER_USER),
        new Bucket(VERIFY_RESEND_IP_PREFIX + clientIp, VERIFICATION_RESENDS_PER_IP));
  }

  public void acquireSignup(String clientIp) {
    acquire(
        "Too many sign-up requests, try again later",
        new Bucket(SIGNUP_IP_PREFIX + clientIp, SIGNUPS_PER_IP));
  }

  /**
   * Counts a hit bucket by bucket and rejects at the first one over its limit. A rejected attempt
   * uses up no other bucket: later ones are not counted and earlier ones get their hit back.
   * Otherwise one user's retries would lock out everybody behind the same IP.
   */
  private void acquire(String message, Bucket... buckets) {
    List<String> countedKeys = new ArrayList<>();
    for (Bucket bucket : buckets) {
      if (rateLimitService.hit(bucket.key(), bucket.limit().window()) > bucket.limit().max()) {
        countedKeys.forEach(rateLimitService::release);
        log.warn("Rate limit hit: {}", bucket.key());
        throw new TooManyRequestsException(message, rateLimitService.retryAfter(bucket.key()));
      }
      countedKeys.add(bucket.key());
    }
  }

  private static String loginUserIpKey(String username, String clientIp) {
    return LOGIN_USER_IP_PREFIX + normalize(username) + ":" + clientIp;
  }

  private static String loginIpKey(String clientIp) {
    return LOGIN_IP_PREFIX + clientIp;
  }

  private static String normalize(String username) {
    return username == null ? "" : NormalizeUtils.lowerTrim(username);
  }

  private record Limit(int max, Duration window) {}

  private record Bucket(String key, Limit limit) {}
}
