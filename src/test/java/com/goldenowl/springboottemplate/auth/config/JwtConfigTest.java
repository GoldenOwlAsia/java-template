package com.goldenowl.springboottemplate.auth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

class JwtConfigTest {

  private final SecretKey key =
      Keys.hmacShaKeyFor("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

  private final JwtDecoder decoder = new JwtConfig().jwtDecoder(key);

  @Test
  void jwtDecoder_acceptsAccessToken() {
    assertEquals("bob", decoder.decode(token("access")).getSubject());
  }

  @Test
  void jwtDecoder_acceptsHs256TokenFromLongSecret() {
    // 64-byte secret: jjwt would default to HS512 unless the signer pins HS256.
    SecretKey longKey = Keys.hmacShaKeyFor(new byte[64]);
    String token =
        Jwts.builder()
            .subject("bob")
            .claim("token_type", "access")
            .expiration(Date.from(Instant.now().plusSeconds(300)))
            .signWith(longKey, Jwts.SIG.HS256)
            .compact();

    assertEquals("bob", new JwtConfig().jwtDecoder(longKey).decode(token).getSubject());
  }

  @Test
  void jwtDecoder_rejectsRefreshTokenAsBearer() {
    assertThrows(JwtValidationException.class, () -> decoder.decode(token("refresh")));
  }

  @Test
  void jwtDecoder_rejectsTokenWithoutType() {
    assertThrows(JwtValidationException.class, () -> decoder.decode(token(null)));
  }

  private String token(String tokenType) {
    Instant now = Instant.now();
    var builder =
        Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject("bob")
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plusSeconds(300)));
    if (tokenType != null) {
      builder.claim("token_type", tokenType);
    }
    return builder.signWith(key).compact();
  }
}
