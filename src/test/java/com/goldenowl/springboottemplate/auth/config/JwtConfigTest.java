package com.goldenowl.springboottemplate.auth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.JwtTestTokens;
import com.goldenowl.springboottemplate.auth.properties.JwtProperties;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

class JwtConfigTest {

  /** From application-dev.yml. */
  private static final String SAMPLE_SECRET = "change-me-to-a-secure-jwt-secret-key-32b";

  private final SecretKey key = JwtTestTokens.key("0123456789abcdef0123456789abcdef");

  private final JwtDecoder decoder = new JwtConfig().jwtDecoder(key);

  @Test
  void jwtDecoder_acceptsAccessToken() {
    assertEquals("bob", decoder.decode(token(key, "access")).getSubject());
  }

  @Test
  void jwtDecoder_acceptsHs256TokenFromLongSecret() {
    SecretKey longKey = JwtTestTokens.key("long-secret-".repeat(6));

    assertEquals(
        "bob", new JwtConfig().jwtDecoder(longKey).decode(token(longKey, "access")).getSubject());
  }

  @Test
  void jwtDecoder_rejectsRefreshTokenAsBearer() {
    assertThrows(JwtValidationException.class, () -> decoder.decode(token(key, "refresh")));
  }

  @Test
  void jwtDecoder_rejectsTokenWithoutType() {
    assertThrows(JwtValidationException.class, () -> decoder.decode(token(key, null)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "only-31-bytes-long-secret-key-!", SAMPLE_SECRET})
  void jwtSecretKey_rejectsMissingShortOrSampleSecret(String secret) {
    assertThrows(IllegalStateException.class, () -> secretKey(secret, "prod"));
  }

  @Test
  void jwtSecretKey_allowsSampleSecretOnDevOnly() {
    assertNotNull(secretKey(SAMPLE_SECRET, ProfileConstant.DEVELOPMENT));
    assertThrows(IllegalStateException.class, () -> secretKey(SAMPLE_SECRET, "staging"));
  }

  @Test
  void jwtSecretKey_acceptsGeneratedSecret() {
    assertNotNull(secretKey("0123456789abcdef0123456789abcdef", "prod"));
  }

  private static SecretKey secretKey(String secret, String profile) {
    JwtProperties properties = new JwtProperties();
    properties.setSecretKey(secret);
    MockEnvironment environment = new MockEnvironment();
    environment.setActiveProfiles(profile);
    return new JwtConfig().jwtSecretKey(properties, environment);
  }

  private static String token(SecretKey key, String tokenType) {
    Map<String, Object> claims = new HashMap<>();
    claims.put("sub", "bob");
    claims.put("exp", Instant.now().plusSeconds(300).getEpochSecond());
    if (tokenType != null) {
      claims.put("token_type", tokenType);
    }
    return JwtTestTokens.sign(key, claims);
  }
}
