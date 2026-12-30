package com.goldenowl.springboottemplate.auth.service;

import java.util.Optional;

/**
 * One-time codes that hand an OAuth2 login over to the frontend: the callback redirects with a code
 * instead of the JWTs, and the frontend exchanges it once via the API.
 */
public interface OAuth2LoginCodeService {

  /** Stores a fresh single-use code for {@code username} and returns it. */
  String issue(String username);

  /** Username for {@code code}, removing it so a second exchange fails. */
  Optional<String> consume(String code);
}
