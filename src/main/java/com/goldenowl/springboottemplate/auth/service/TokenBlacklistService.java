package com.goldenowl.springboottemplate.auth.service;

import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import java.time.Duration;

/**
 * Revocation by JWT {@code jti}; takes already-verified claims from {@link JwtService#parse}.
 *
 * <p>When the store is down, access tokens are still accepted (fail open) but refreshing is not
 * (fail closed): the two refresh checks throw {@link InvalidTokenException}, a 401.
 */
public interface TokenBlacklistService {

  /** Revokes the token until it expires; the key prefix follows its {@code token_type}. */
  void blacklist(TokenClaims token);

  /** First caller wins (SET NX); a reused or blacklisted refresh token returns false. */
  boolean tryConsumeRefreshToken(TokenClaims refreshToken);

  /** Revokes every token of one session for {@code ttl}, which must outlive its longest token. */
  void revokeFamily(String familyId, Duration ttl);

  /** Checked before a refresh. */
  boolean isFamilyRevoked(String familyId);

  /** Its own {@code jti} or its whole session revoked; a single Redis round trip. */
  boolean isAccessTokenBlacklisted(TokenClaims accessToken);
}
