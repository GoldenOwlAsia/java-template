package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.goldenowl.springboottemplate.auth.JwtTestTokens;
import com.goldenowl.springboottemplate.auth.service.JwtService.Session;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.user.entity.PermissionEntity;
import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.nimbusds.jose.CompressionAlgorithm;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEHeader;
import com.nimbusds.jose.crypto.DirectEncrypter;
import com.nimbusds.jwt.EncryptedJWT;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class JwtServiceImplTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private static final Session SESSION = new Session("family-1", NOW.minus(Duration.ofDays(2)));

  /**
   * Issued by the template when it still used jjwt, with {@link #KEY} at {@link #NOW} for one day.
   */
  private static final String JJWT_REFRESH_TOKEN =
      "eyJhbGciOiJIUzI1NiJ9."
          + "eyJqdGkiOiJiZjdmNjI3Yy0wYmY2LTQ2MTktODIxNy0zNTJjZTZmOGI2MzIiLCJzdWIiOiJhbGljZSIs"
          + "InRva2VuX3R5cGUiOiJyZWZyZXNoIiwiZmlkIjoiZmFtaWx5LTEiLCJpYXQiOjE3NjcyMjU2MDAsImV4"
          + "cCI6MTc2NzMxMjAwMCwiYXV0aF90aW1lIjoxNzY3MDUyODAwfQ."
          + "82jlEF5dSPDzLWBb0ynCCMwjH9DpI3UDGGRvNQJDE1s";

  private static final SecretKey KEY = JwtTestTokens.key("my-super-secure-jwt-secret-key-test");

  private JwtServiceImpl jwtService;

  private UserEntity user;

  @BeforeEach
  void setUp() {
    jwtService = new JwtServiceImpl(KEY, CLOCK);

    PermissionEntity read = new PermissionEntity();
    read.setName("ARTICLE_READ");
    RoleEntity userRole = new RoleEntity();
    userRole.setName("USER");
    userRole.setPermissions(Set.of(read));
    RoleEntity editorRole = new RoleEntity();
    editorRole.setName("EDITOR");
    editorRole.setPermissions(Set.of(read));

    user =
        UserEntity.builder()
            .username("alice")
            .email("alice@example.com")
            .name("Alice")
            .status(UserStatus.ACTIVE)
            .roles(Set.of(userRole, editorRole))
            .build();
  }

  @Test
  void generateToken_parsesAsAccessTokenWithSubjectJtiAndExpiry() {
    TokenClaims claims =
        jwtService
            .parse(jwtService.generateToken(user, SESSION, Duration.ofMinutes(5)))
            .orElseThrow();

    assertTrue(claims.isAccessToken());
    assertFalse(claims.isRefreshToken());
    assertEquals("alice", claims.subject());
    assertFalse(claims.id().isBlank());
    assertEquals(NOW.plus(Duration.ofMinutes(5)), claims.expiresAt());
  }

  @Test
  void generateRefreshToken_parsesAsRefreshTokenWithSession() {
    TokenClaims claims =
        jwtService
            .parse(jwtService.generateRefreshToken(user, SESSION, Duration.ofDays(1)))
            .orElseThrow();

    assertTrue(claims.isRefreshToken());
    assertEquals("alice", claims.subject());
    assertEquals("family-1", claims.familyId());
    assertEquals(SESSION.authTime(), claims.authTime());
  }

  /** Sessions opened before the switch from jjwt must survive it. */
  @Test
  void parse_acceptsTokenIssuedByJjwt() {
    TokenClaims claims = jwtService.parse(JJWT_REFRESH_TOKEN).orElseThrow();

    assertTrue(claims.isRefreshToken());
    assertEquals("alice", claims.subject());
    assertEquals("family-1", claims.familyId());
    assertEquals(SESSION.authTime(), claims.authTime());
    assertEquals(NOW.plus(Duration.ofDays(1)), claims.expiresAt());
  }

  /** Only signed tokens are read, so a compressed payload is never unpacked. */
  @Test
  void parse_rejectsEncryptedToken() throws Exception {
    EncryptedJWT encrypted =
        new EncryptedJWT(
            new JWEHeader.Builder(JWEAlgorithm.DIR, EncryptionMethod.A128CBC_HS256)
                .compressionAlgorithm(CompressionAlgorithm.DEF)
                .build(),
            validClaims());
    encrypted.encrypt(new DirectEncrypter(new byte[32]));

    assertTrue(jwtService.parse(encrypted.serialize()).isEmpty());
  }

  @Test
  void parse_rejectsUnsignedToken() {
    assertTrue(jwtService.parse(new PlainJWT(validClaims()).serialize()).isEmpty());
  }

  @Test
  void parse_rejectsTokenWithoutExpiry() {
    assertTrue(jwtService.parse(JwtTestTokens.sign(KEY, Map.of("sub", "alice"))).isEmpty());
  }

  @Test
  void generateToken_carriesFamilyButNotAuthTime() {
    TokenClaims claims =
        jwtService
            .parse(jwtService.generateToken(user, SESSION, Duration.ofMinutes(5)))
            .orElseThrow();

    assertEquals("family-1", claims.familyId());
    assertNull(claims.authTime());
  }

  @Test
  void parse_legacyTokenWithoutSession_isFamilyOfOne() {
    String legacy =
        JwtTestTokens.sign(
            KEY,
            Map.of(
                "jti", "legacy-jti",
                "sub", "alice",
                "token_type", "refresh",
                "exp", NOW.plusSeconds(300).getEpochSecond()));

    TokenClaims claims = jwtService.parse(legacy).orElseThrow();

    assertNull(claims.familyId());
    assertEquals("legacy-jti", claims.family());
  }

  @Test
  void generateToken_listsEachPermissionOnce() {
    String token = jwtService.generateToken(user, SESSION, Duration.ofMinutes(5));

    Map<?, ?> payload = decodePayload(token);
    assertEquals(List.of("ARTICLE_READ"), payload.get("permissions"));
  }

  /** Nothing else in the header: Spring would add a key id, which is a hash of the secret. */
  @Test
  void generateToken_headerIsOnlyHs256EvenForLongSecret() {
    JwtServiceImpl longKeyService =
        new JwtServiceImpl(JwtTestTokens.key("long-secret-".repeat(6)), CLOCK);

    String token = longKeyService.generateToken(user, SESSION, Duration.ofMinutes(5));

    String header =
        new String(
            Base64.getUrlDecoder().decode(token.substring(0, token.indexOf('.'))),
            StandardCharsets.UTF_8);
    assertEquals("{\"alg\":\"HS256\"}", header);
  }

  @Test
  void parse_rejectsGarbageAndBlank() {
    assertTrue(jwtService.parse("not-a-jwt").isEmpty());
    assertTrue(jwtService.parse(" ").isEmpty());
    assertTrue(jwtService.parse(null).isEmpty());
  }

  /** One second late is late: the 60 seconds Spring allows by default are turned off. */
  @Test
  void parse_rejectsExpiredToken() {
    String token = jwtService.generateToken(user, SESSION, Duration.ofMinutes(5));
    JwtServiceImpl later =
        new JwtServiceImpl(
            KEY, Clock.fixed(NOW.plus(Duration.ofMinutes(5)).plusSeconds(1), ZoneOffset.UTC));

    assertTrue(later.parse(token).isEmpty());
  }

  @Test
  void parse_rejectsBadSignature() {
    JwtServiceImpl forger =
        new JwtServiceImpl(JwtTestTokens.key("another-super-secure-jwt-secret-key!"), CLOCK);

    String forged = forger.generateToken(user, SESSION, Duration.ofMinutes(5));

    assertTrue(jwtService.parse(forged).isEmpty());
  }

  private static JWTClaimsSet validClaims() {
    return new JWTClaimsSet.Builder()
        .subject("alice")
        .expirationTime(Date.from(NOW.plusSeconds(300)))
        .build();
  }

  private static Map<?, ?> decodePayload(String token) {
    String payload = token.split("\\.")[1];
    return JsonMapper.builder()
        .build()
        .readValue(Base64.getUrlDecoder().decode(payload), Map.class);
  }
}
