package com.goldenowl.springboottemplate.auth.properties;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Compose passes an unset OAUTH2_REDIRECT_URI as an empty string; that must stop startup. */
class OAuth2PropertiesTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner().withUserConfiguration(Config.class);

  @Test
  void blankRedirectUri_failsStartup() {
    runner
        .withPropertyValues("goldenowl.oauth2.redirect-uri=")
        .run(context -> assertNotNull(context.getStartupFailure()));
  }

  @Test
  void redirectUriSet_starts() {
    runner
        .withPropertyValues("goldenowl.oauth2.redirect-uri=https://app.example.com/callback")
        .run(context -> assertNull(context.getStartupFailure()));
  }

  @EnableConfigurationProperties(OAuth2Properties.class)
  static class Config {}
}
