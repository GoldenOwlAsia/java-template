package com.goldenowl.springboottemplate.auth.utils;

import java.util.Optional;
import lombok.experimental.UtilityClass;
import org.springframework.util.StringUtils;

@UtilityClass
public class BearerTokenUtils {

  private static final String BEARER_PREFIX = "Bearer ";

  /** Token from an {@code Authorization: Bearer <token>} header value, if it has one. */
  public static Optional<String> fromAuthorizationHeader(String header) {
    if (header == null || !header.startsWith(BEARER_PREFIX)) {
      return Optional.empty();
    }
    String token = header.substring(BEARER_PREFIX.length()).trim();
    return StringUtils.hasText(token) ? Optional.of(token) : Optional.empty();
  }
}
