package com.goldenowl.springboottemplate.auth.service;

import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface JwtService {

  String generateToken(UserEntity user, Session session, Duration expiry);

  String generateRefreshToken(UserEntity user, Session session, Duration expiry);

  /**
   * Verifies signature and expiry once and returns the claims callers need; empty for anything
   * malformed, forged or expired.
   */
  Optional<TokenClaims> parse(String token);

  /**
   * One login. Every token rotated from it shares {@code familyId}, so a detected reuse revokes
   * them all; {@code authTime} (OIDC {@code auth_time}) caps how long refreshing can extend it.
   */
  record Session(String familyId, Instant authTime) {

    public static Session start(Instant now) {
      return new Session(UUID.randomUUID().toString(), now);
    }
  }

  /**
   * The verified claims of one token, so nothing has to parse it twice. {@code familyId} and {@code
   * authTime} are null on tokens issued before sessions existed.
   */
  record TokenClaims(
      String id,
      String subject,
      String type,
      Instant expiresAt,
      String familyId,
      Instant authTime) {

    public TokenClaims(String id, String subject, String type, Instant expiresAt) {
      this(id, subject, type, expiresAt, null, null);
    }

    public boolean isAccessToken() {
      return JwtClaimConstant.ACCESS_TOKEN.equals(type);
    }

    public boolean isRefreshToken() {
      return JwtClaimConstant.REFRESH_TOKEN.equals(type);
    }

    /** The session to revoke; a token from before sessions existed is a family of one. */
    public String family() {
      return familyId != null ? familyId : id;
    }
  }
}
