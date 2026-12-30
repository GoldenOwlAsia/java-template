package com.goldenowl.springboottemplate.auth.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthRateLimiterTest {

  private static final String IP = "203.0.113.7";

  private static final Duration LOGIN_WINDOW = Duration.ofMinutes(15);

  @Mock private RateLimitService rateLimitService;

  @InjectMocks private AuthRateLimiter authRateLimiter;

  @Test
  void acquireLogin_countsBothBucketsAndPassesAtTheLimit() {
    when(rateLimitService.hit("login:bob:" + IP, LOGIN_WINDOW)).thenReturn(5L);
    when(rateLimitService.hit("login-ip:" + IP, LOGIN_WINDOW)).thenReturn(20L);

    assertDoesNotThrow(() -> authRateLimiter.acquireLogin("Bob", IP));
    verify(rateLimitService, never()).retryAfter(anyString());
  }

  @Test
  void acquireLogin_blockedUserDoesNotUseUpTheIpBucket() {
    when(rateLimitService.hit("login:bob:" + IP, LOGIN_WINDOW)).thenReturn(6L);
    when(rateLimitService.retryAfter("login:bob:" + IP)).thenReturn(Duration.ofSeconds(30));

    TooManyRequestsException ex =
        assertThrows(TooManyRequestsException.class, () -> authRateLimiter.acquireLogin("bob", IP));
    assertEquals(Duration.ofSeconds(30), ex.getRetryAfter());
    verify(rateLimitService, never()).hit("login-ip:" + IP, LOGIN_WINDOW);
  }

  @Test
  void acquireLogin_blockedIpGivesTheUserHitBack() {
    when(rateLimitService.hit("login:bob:" + IP, LOGIN_WINDOW)).thenReturn(1L);
    when(rateLimitService.hit("login-ip:" + IP, LOGIN_WINDOW)).thenReturn(21L);
    when(rateLimitService.retryAfter("login-ip:" + IP)).thenReturn(Duration.ofSeconds(600));

    TooManyRequestsException ex =
        assertThrows(TooManyRequestsException.class, () -> authRateLimiter.acquireLogin("bob", IP));
    assertEquals(Duration.ofSeconds(600), ex.getRetryAfter());
    verify(rateLimitService).release("login:bob:" + IP);
    verify(rateLimitService, never()).release("login-ip:" + IP);
  }

  @Test
  void acquireLogin_failsOpenWhenStoreIsDown() {
    when(rateLimitService.hit(anyString(), any())).thenReturn(0L);

    assertDoesNotThrow(() -> authRateLimiter.acquireLogin("bob", IP));
  }

  @Test
  void recordLoginSuccess_resetsUserIpAndReleasesIpBucket() {
    authRateLimiter.recordLoginSuccess("Bob", IP);

    verify(rateLimitService).reset("login:bob:" + IP);
    verify(rateLimitService).release("login-ip:" + IP);
    verify(rateLimitService, never()).reset("login-ip:" + IP);
  }

  @Test
  void acquireVerificationResend_countsUserAndIpBuckets() {
    when(rateLimitService.hit("verify-resend:bob", Duration.ofHours(1))).thenReturn(1L);
    when(rateLimitService.hit("verify-resend-ip:" + IP, Duration.ofHours(1))).thenReturn(1L);

    assertDoesNotThrow(() -> authRateLimiter.acquireVerificationResend("bob", IP));
  }

  @Test
  void acquireSignup_blocksOverLimit() {
    when(rateLimitService.hit("signup-ip:" + IP, Duration.ofHours(1))).thenReturn(11L);
    when(rateLimitService.retryAfter("signup-ip:" + IP)).thenReturn(Duration.ofMinutes(20));

    TooManyRequestsException ex =
        assertThrows(TooManyRequestsException.class, () -> authRateLimiter.acquireSignup(IP));
    assertEquals(Duration.ofMinutes(20), ex.getRetryAfter());
  }
}
