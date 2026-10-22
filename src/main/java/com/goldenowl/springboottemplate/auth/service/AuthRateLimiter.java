package com.goldenowl.springboottemplate.auth.service;

import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import com.goldenowl.springboottemplate.app.utils.NormalizeUtils;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Rate-limit policy for public auth endpoints.
 *
 * <p>Login counts failures only, keyed by username+IP so an attacker elsewhere cannot lock a user
 * out, plus a per-IP cap against credential stuffing. Tune limits here.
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

  private final RateLimitService rateLimitService;

  public void checkLogin(String username, String clientIp) {
    ensureNotBlocked(
        "Too many failed login attempts, try again later",
        new Bucket(loginUserIpKey(username, clientIp), LOGIN_FAILURES_PER_USER_IP),
        new Bucket("login-ip:" + clientIp, LOGIN_FAILURES_PER_IP));
  }

  public void recordLoginFailure(String username, String clientIp) {
    rateLimitService.recordHit(
        loginUserIpKey(username, clientIp), LOGIN_FAILURES_PER_USER_IP.window());
    rateLimitService.recordHit("login-ip:" + clientIp, LOGIN_FAILURES_PER_IP.window());
  }

  public void recordLoginSuccess(String username, String clientIp) {
    rateLimitService.reset(loginUserIpKey(username, clientIp));
  }

  public void acquireVerificationResend(String username, String clientIp) {
    acquire(
        "Too many verification requests, try again later",
        new Bucket("verify-resend:" + normalize(username), VERIFICATION_RESENDS_PER_USER),
        new Bucket("verify-resend-ip:" + clientIp, VERIFICATION_RESENDS_PER_IP));
  }

  public void acquireSignup(String clientIp) {
    acquire(
        "Too many sign-up requests, try again later",
        new Bucket("signup-ip:" + clientIp, SIGNUPS_PER_IP));
  }

  private void acquire(String message, Bucket... buckets) {
    ensureNotBlocked(message, buckets);
    for (Bucket bucket : buckets) {
      rateLimitService.recordHit(bucket.key(), bucket.limit().window());
    }
  }

  private void ensureNotBlocked(String message, Bucket... buckets) {
    List<String> blockedKeys = new ArrayList<>();
    Duration retryAfter = Duration.ZERO;
    for (Bucket bucket : buckets) {
      Optional<Duration> blockedFor =
          rateLimitService.blockedFor(bucket.key(), bucket.limit().max());
      if (blockedFor.isPresent()) {
        blockedKeys.add(bucket.key());
        retryAfter = retryAfter.compareTo(blockedFor.get()) >= 0 ? retryAfter : blockedFor.get();
      }
    }
    if (!blockedKeys.isEmpty()) {
      log.warn("Rate limit hit: {}", blockedKeys);
      throw new TooManyRequestsException(message, retryAfter);
    }
  }

  private static String loginUserIpKey(String username, String clientIp) {
    return "login:" + normalize(username) + ":" + clientIp;
  }

  private static String normalize(String username) {
    return username == null ? "" : NormalizeUtils.lowerTrim(username);
  }

  private record Limit(int max, Duration window) {}

  private record Bucket(String key, Limit limit) {}
}
