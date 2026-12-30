package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import io.lettuce.core.RedisConnectionException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class TokenBlacklistServiceImplTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private static final String JTI = "token-jti-1";

  @Mock private StringRedisTemplate stringRedisTemplate;

  @Mock private ValueOperations<String, String> valueOperations;

  private TokenBlacklistServiceImpl blacklistService;

  @BeforeEach
  void setUp() {
    blacklistService =
        new TokenBlacklistServiceImpl(stringRedisTemplate, Clock.fixed(NOW, ZoneOffset.UTC));
  }

  @Test
  void blacklist_accessTokenStoresJtiKeyWithTtlUntilExpiry() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

    blacklistService.blacklist(access(NOW.plusSeconds(120)));

    verify(valueOperations).set("auth:blacklist:access:" + JTI, "1", Duration.ofSeconds(120));
  }

  @Test
  void blacklist_refreshTokenUsesRefreshPrefix() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

    blacklistService.blacklist(refresh(NOW.plusSeconds(60)));

    verify(valueOperations).set("auth:blacklist:refresh:" + JTI, "1", Duration.ofSeconds(60));
  }

  @Test
  void blacklist_skipsExpiredToken() {
    blacklistService.blacklist(access(NOW.minusSeconds(5)));

    verifyNoInteractions(stringRedisTemplate);
  }

  @Test
  void blacklist_skipsTokenWithoutJti() {
    blacklistService.blacklist(
        new TokenClaims(null, "alice", JwtClaimConstant.ACCESS_TOKEN, NOW.plusSeconds(60)));

    verifyNoInteractions(stringRedisTemplate);
  }

  @Test
  void blacklist_skipsWhenRedisDown() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    doThrow(new RedisConnectionException("down"))
        .when(valueOperations)
        .set(anyString(), anyString(), any(Duration.class));

    assertDoesNotThrow(() -> blacklistService.blacklist(access(NOW.plusSeconds(60))));
  }

  @Test
  void tryConsumeRefreshToken_returnsTrueOnFirstUse() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.setIfAbsent(
            eq("auth:blacklist:refresh:" + JTI), eq("1"), any(Duration.class)))
        .thenReturn(true);

    assertTrue(blacklistService.tryConsumeRefreshToken(refresh(NOW.plusSeconds(60))));
  }

  @Test
  void tryConsumeRefreshToken_returnsFalseWhenAlreadyUsed() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
        .thenReturn(false);

    assertFalse(blacklistService.tryConsumeRefreshToken(refresh(NOW.plusSeconds(60))));
  }

  @Test
  void tryConsumeRefreshToken_failsClosedWhenRedisDown() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
        .thenThrow(new RedisConnectionException("down"));
    TokenClaims token = refresh(NOW.plusSeconds(60));

    assertThrows(InvalidTokenException.class, () -> blacklistService.tryConsumeRefreshToken(token));
  }

  @Test
  void isAccessTokenBlacklisted_checksJtiAndFamilyInOneCall() {
    when(stringRedisTemplate.countExistingKeys(
            List.of("auth:blacklist:access:" + JTI, "auth:blacklist:family:family-1")))
        .thenReturn(1L);

    assertTrue(blacklistService.isAccessTokenBlacklisted(sessionAccess()));
  }

  @Test
  void isAccessTokenBlacklisted_legacyTokenChecksJtiOnly() {
    when(stringRedisTemplate.countExistingKeys(List.of("auth:blacklist:access:" + JTI)))
        .thenReturn(0L);

    assertFalse(blacklistService.isAccessTokenBlacklisted(access(NOW.plusSeconds(60))));
  }

  @Test
  void isAccessTokenBlacklisted_returnsFalseWhenRedisDown() {
    when(stringRedisTemplate.countExistingKeys(anyList()))
        .thenThrow(new RedisConnectionException("down"));

    assertFalse(blacklistService.isAccessTokenBlacklisted(sessionAccess()));
  }

  @Test
  void revokeFamily_storesFamilyKeyWithTtl() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

    blacklistService.revokeFamily("family-1", Duration.ofDays(7));

    verify(valueOperations).set("auth:blacklist:family:family-1", "1", Duration.ofDays(7));
  }

  @Test
  void isFamilyRevoked_checksFamilyKeyAndFailsClosed() {
    when(stringRedisTemplate.hasKey("auth:blacklist:family:family-1"))
        .thenReturn(true)
        .thenThrow(new RedisConnectionException("down"));

    assertTrue(blacklistService.isFamilyRevoked("family-1"));
    assertThrows(InvalidTokenException.class, () -> blacklistService.isFamilyRevoked("family-1"));
  }

  private static TokenClaims sessionAccess() {
    return new TokenClaims(
        JTI, "alice", JwtClaimConstant.ACCESS_TOKEN, NOW.plusSeconds(60), "family-1", null);
  }

  private static TokenClaims access(Instant expiresAt) {
    return new TokenClaims(JTI, "alice", JwtClaimConstant.ACCESS_TOKEN, expiresAt);
  }

  private static TokenClaims refresh(Instant expiresAt) {
    return new TokenClaims(JTI, "alice", JwtClaimConstant.REFRESH_TOKEN, expiresAt);
  }
}
