package com.goldenowl.springboottemplate.auth.handler;

import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import com.goldenowl.springboottemplate.auth.service.OAuth2LoginCodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Redirects the browser to the frontend with a one-time code. Tokens never appear in the callback
 * response; the frontend exchanges the code at {@code POST /api/v1/auth/oauth2/token}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuth2LoginSuccessHandler implements AuthenticationSuccessHandler {

  private final OAuth2LoginCodeService oauth2LoginCodeService;

  private final OAuth2Properties oauth2Properties;

  @Override
  public void onAuthenticationSuccess(
      HttpServletRequest request, HttpServletResponse response, Authentication authentication)
      throws IOException {
    // The session existed only for the OAuth2 handshake; the client continues with the JWT.
    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
    SecurityContextHolder.clearContext();

    UriComponentsBuilder target =
        UriComponentsBuilder.fromUriString(oauth2Properties.getRedirectUri());
    try {
      target.queryParam("code", oauth2LoginCodeService.issue(authentication.getName()));
    } catch (RuntimeException ex) {
      log.error("Could not issue OAuth2 login code for {}", authentication.getName(), ex);
      target.queryParam("error", "server_error");
    }
    response.sendRedirect(target.encode().build().toUriString());
  }
}
