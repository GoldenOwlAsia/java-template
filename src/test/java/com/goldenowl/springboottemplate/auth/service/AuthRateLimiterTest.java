package com.goldenowl.springboottemplate.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthRateLimiterTest {

  private static final String IP = "203.0.113.7";

  @Mock private RateLimitService rateLimitService;

  @InjectMocks private AuthRateLimiter authRateLimiter;

  @Test
  void checkLogin_passesWhenNoBucketIsFull() {
    when(rateLimitService.blockedFor(anyString(), anyInt())).thenReturn(Optional.empty());

    authRateLimiter.checkLogin("Bob", IP);

    verify(rateLimitService).blockedFor("login:bob:" + IP, 5);
    verify(rateLimitService).blockedFor("login-ip:" + IP, 20);
    verify(rateLimitService, never()).recordHit(anyString(), any());
  }

  @Test
  void checkLogin_throwsWithLongestRetryAfter() {
    when(rateLimitService.blockedFor("login:bob:" + IP, 5))
        .thenReturn(Optional.of(Duration.ofSeconds(30)));
    when(rateLimitService.blockedFor("login-ip:" + IP, 20))
        .thenReturn(Optional.of(Duration.ofSeconds(600)));

    TooManyRequestsException ex =
        assertThrows(TooManyRequestsException.class, () -> authRateLimiter.checkLogin("bob", IP));
    assertEquals(Duration.ofSeconds(600), ex.getRetryAfter());
  }

  @Test
  void recordLoginFailure_countsUserIpAndIpBuckets() {
    authRateLimiter.recordLoginFailure("Bob", IP);

    verify(rateLimitService).recordHit("login:bob:" + IP, Duration.ofMinutes(15));
    verify(rateLimitService).recordHit("login-ip:" + IP, Duration.ofMinutes(15));
  }

  @Test
  void recordLoginSuccess_resetsOnlyUserIpBucket() {
    authRateLimiter.recordLoginSuccess("bob", IP);

    verify(rateLimitService).reset("login:bob:" + IP);
    verify(rateLimitService, never()).reset("login-ip:" + IP);
  }

  @Test
  void acquireVerificationResend_recordsBothBucketsWhenAllowed() {
    when(rateLimitService.blockedFor(anyString(), anyInt())).thenReturn(Optional.empty());

    authRateLimiter.acquireVerificationResend("bob", IP);

    verify(rateLimitService).recordHit("verify-resend:bob", Duration.ofHours(1));
    verify(rateLimitService).recordHit("verify-resend-ip:" + IP, Duration.ofHours(1));
  }

  @Test
  void acquireSignup_blocksWithoutRecordingHit() {
    when(rateLimitService.blockedFor("signup-ip:" + IP, 10))
        .thenReturn(Optional.of(Duration.ofMinutes(20)));

    assertThrows(TooManyRequestsException.class, () -> authRateLimiter.acquireSignup(IP));
    verify(rateLimitService, never()).recordHit(anyString(), any());
  }
}
