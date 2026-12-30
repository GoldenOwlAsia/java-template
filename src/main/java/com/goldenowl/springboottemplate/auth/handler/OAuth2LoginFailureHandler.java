package com.goldenowl.springboottemplate.auth.handler;

import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/** Sends the browser back to the frontend with {@code ?error=}; details stay in the server log. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2LoginFailureHandler implements AuthenticationFailureHandler {

  private final OAuth2Properties oauth2Properties;

  @Override
  public void onAuthenticationFailure(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
      throws IOException {
    // Not an error: this also runs when the user cancels on the provider's page.
    log.warn("OAuth2 authentication failed", exception);
    response.sendRedirect(
        UriComponentsBuilder.fromUriString(oauth2Properties.getRedirectUri())
            .queryParam("error", "oauth2_failed")
            .encode()
            .build()
            .toUriString());
  }
}
