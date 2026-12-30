package com.goldenowl.springboottemplate.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import lombok.experimental.UtilityClass;

/** Tokens the app itself never issues: expired, forged or missing a claim. */
@UtilityClass
public class JwtTestTokens {

  public static SecretKey key(String secret) {
    return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  /** Signs the claims as they are, HS256; {@code iat} and {@code exp} are epoch seconds. */
  public static String sign(SecretKey key, Map<String, Object> claims) {
    try {
      JWSObject token = new JWSObject(new JWSHeader(JWSAlgorithm.HS256), new Payload(claims));
      token.sign(new MACSigner(key));
      return token.serialize();
    } catch (JOSEException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
