package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.service.JwtService;
import com.goldenowl.springboottemplate.auth.service.JwtService.Session;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.user.entity.PermissionEntity;
import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

@Service
class JwtServiceImpl implements JwtService {

  /** Must match the algorithm the Bearer decoder in JwtConfig accepts. */
  private static final MacAlgorithm ALGORITHM = MacAlgorithm.HS256;

  private final Clock clock;

  private final JwtEncoder encoder;

  private final JwtDecoder decoder;

  JwtServiceImpl(SecretKey jwtSecretKey, Clock clock) {
    this.clock = clock;
    // Not NimbusJwtEncoder.withSecretKey: it puts a key id, a hash of the secret, in every token.
    this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey));
    this.decoder = decoder(jwtSecretKey, clock);
  }

  @Override
  public String generateToken(UserEntity user, Session session, Duration expiry) {
    return sign(
        baseClaims(user, session, expiry, JwtClaimConstant.ACCESS_TOKEN)
            .claim(JwtClaimConstant.ROLES, getRoles(user))
            .claim(JwtClaimConstant.PERMISSIONS, getPermissions(user)));
  }

  @Override
  public String generateRefreshToken(UserEntity user, Session session, Duration expiry) {
    return sign(
        baseClaims(user, session, expiry, JwtClaimConstant.REFRESH_TOKEN)
            .claim(JwtClaimConstant.AUTH_TIME, session.authTime().getEpochSecond()));
  }

  @Override
  public Optional<TokenClaims> parse(String token) {
    if (token == null || token.isBlank()) {
      return Optional.empty();
    }
    try {
      Jwt jwt = decoder.decode(token);
      return Optional.of(
          new TokenClaims(
              jwt.getId(),
              jwt.getSubject(),
              jwt.getClaimAsString(JwtClaimConstant.TOKEN_TYPE),
              jwt.getExpiresAt(),
              jwt.getClaimAsString(JwtClaimConstant.FAMILY_ID),
              jwt.getClaimAsInstant(JwtClaimConstant.AUTH_TIME)));
    } catch (JwtException | IllegalArgumentException ex) {
      return Optional.empty();
    }
  }

  /** Unlike the Bearer decoder this one reads both token types; callers check the type. */
  private static JwtDecoder decoder(SecretKey key, Clock clock) {
    // Spring allows 60 seconds after expiry by default; a refresh token gets none.
    JwtTimestampValidator expiry = new JwtTimestampValidator(Duration.ZERO);
    expiry.setClock(clock);
    expiry.setAllowEmptyExpiryClaim(false);
    NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(ALGORITHM).build();
    decoder.setJwtValidator(expiry);
    return decoder;
  }

  private String sign(JwtClaimsSet.Builder claims) {
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(ALGORITHM).build(), claims.build()))
        .getTokenValue();
  }

  private JwtClaimsSet.Builder baseClaims(
      UserEntity user, Session session, Duration expiry, String tokenType) {
    Instant now = clock.instant();
    return JwtClaimsSet.builder()
        .id(UUID.randomUUID().toString())
        .subject(user.getUsername())
        .claim(JwtClaimConstant.TOKEN_TYPE, tokenType)
        .claim(JwtClaimConstant.FAMILY_ID, session.familyId())
        .issuedAt(now)
        .expiresAt(now.plus(expiry));
  }

  private static List<String> getRoles(UserEntity user) {
    return user.getRoles().stream().map(RoleEntity::getName).toList();
  }

  private static List<String> getPermissions(UserEntity user) {
    return user.getRoles().stream()
        .flatMap(role -> role.getPermissions().stream())
        .map(PermissionEntity::getName)
        .distinct()
        .toList();
  }
}
