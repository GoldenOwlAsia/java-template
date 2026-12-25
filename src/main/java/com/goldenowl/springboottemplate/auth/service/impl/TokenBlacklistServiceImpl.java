package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@Profile("!" + ProfileConstant.TEST)
@RequiredArgsConstructor
@Slf4j
class TokenBlacklistServiceImpl implements TokenBlacklistService {

  private static final String ACCESS_TOKEN_KEY_PREFIX = "auth:blacklist:access:";

  private static final String REFRESH_TOKEN_KEY_PREFIX = "auth:blacklist:refresh:";

  private static final String FAMILY_KEY_PREFIX = "auth:blacklist:family:";

  private final StringRedisTemplate stringRedisTemplate;

  private final Clock clock;

  @Override
  public void blacklist(TokenClaims token) {
    String prefix = token.isRefreshToken() ? REFRESH_TOKEN_KEY_PREFIX : ACCESS_TOKEN_KEY_PREFIX;
    entryFor(prefix, token)
        .ifPresent(
            entry -> {
              try {
                stringRedisTemplate.opsForValue().set(entry.key(), "1", entry.ttl());
              } catch (Exception ex) {
                log.warn("Redis unavailable; skip blacklisting token: {}", ex.getMessage());
              }
            });
  }

  @Override
  public boolean tryConsumeRefreshToken(TokenClaims refreshToken) {
    Optional<BlacklistEntry> entry = entryFor(REFRESH_TOKEN_KEY_PREFIX, refreshToken);
    if (entry.isEmpty()) {
      return false;
    }
    try {
      return Boolean.TRUE.equals(
          stringRedisTemplate.opsForValue().setIfAbsent(entry.get().key(), "1", entry.get().ttl()));
    } catch (Exception ex) {
      throw refreshNotVerifiable(ex);
    }
  }

  @Override
  public void revokeFamily(String familyId, Duration ttl) {
    if (!StringUtils.hasText(familyId)) {
      return;
    }
    try {
      stringRedisTemplate.opsForValue().set(FAMILY_KEY_PREFIX + familyId, "1", ttl);
    } catch (Exception ex) {
      log.warn("Redis unavailable; skip revoking session {}: {}", familyId, ex.getMessage());
    }
  }

  @Override
  public boolean isFamilyRevoked(String familyId) {
    if (!StringUtils.hasText(familyId)) {
      return false;
    }
    try {
      return Boolean.TRUE.equals(stringRedisTemplate.hasKey(FAMILY_KEY_PREFIX + familyId));
    } catch (Exception ex) {
      throw refreshNotVerifiable(ex);
    }
  }

  @Override
  public boolean isAccessTokenBlacklisted(TokenClaims accessToken) {
    List<String> keys = new ArrayList<>(2);
    if (StringUtils.hasText(accessToken.id())) {
      keys.add(ACCESS_TOKEN_KEY_PREFIX + accessToken.id());
    }
    if (StringUtils.hasText(accessToken.familyId())) {
      keys.add(FAMILY_KEY_PREFIX + accessToken.familyId());
    }
    if (keys.isEmpty()) {
      return false;
    }
    try {
      // EXISTS k1 k2: one round trip for both checks.
      Long found = stringRedisTemplate.countExistingKeys(keys);
      return found != null && found > 0;
    } catch (Exception ex) {
      log.warn("Redis unavailable; treat token as not blacklisted: {}", ex.getMessage());
      return false;
    }
  }

  /**
   * Refresh fails closed, unlike the rest of this class: without Redis a copied token could be
   * replayed for days. Not {@code false}: that would look like theft and end the session.
   */
  private static InvalidTokenException refreshNotVerifiable(Exception ex) {
    log.warn("Redis unavailable; reject refresh: {}", ex.getMessage());
    return new InvalidTokenException("Session could not be verified, log in again");
  }

  /** Key + TTL until the JWT expires; empty when there is nothing left to revoke. */
  private Optional<BlacklistEntry> entryFor(String keyPrefix, TokenClaims token) {
    if (!StringUtils.hasText(token.id())) {
      return Optional.empty();
    }
    Duration ttl = Duration.between(clock.instant(), token.expiresAt());
    if (ttl.isNegative() || ttl.isZero()) {
      return Optional.empty();
    }
    return Optional.of(new BlacklistEntry(keyPrefix + token.id(), ttl));
  }

  private record BlacklistEntry(String key, Duration ttl) {}
}
