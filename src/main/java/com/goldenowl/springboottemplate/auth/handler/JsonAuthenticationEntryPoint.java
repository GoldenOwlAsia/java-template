package com.goldenowl.springboottemplate.auth.handler;

import com.goldenowl.springboottemplate.app.exception.ErrorResponseWriter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 401 for every unauthenticated API call, browsers included (no redirect to Google: the frontend
 * starts OAuth2 itself). Keeps the RFC 6750 {@code WWW-Authenticate} header, adds a JSON body.
 */
@Component
@RequiredArgsConstructor
public class JsonAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private final AuthenticationEntryPoint bearerHeaders = new BearerTokenAuthenticationEntryPoint();

  private final ErrorResponseWriter errorResponseWriter;

  @Override
  public void commence(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
      throws IOException, ServletException {
    bearerHeaders.commence(request, response, ex);
    // The decoder's message names the failed check (expiry time, claim); keep that in the header.
    String message =
        ex instanceof InvalidBearerTokenException
            ? "Invalid or expired access token"
            : "Authentication required";
    errorResponseWriter.write(request, response, HttpStatus.UNAUTHORIZED, message);
  }
}
