package com.goldenowl.springboottemplate.auth.handler;

import com.goldenowl.springboottemplate.app.exception.ErrorResponseWriter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * 403 from URL rules in SecurityConfig. {@code @PreAuthorize} denials go through
 * GlobalExceptionHandler instead; both produce the same JSON.
 */
@Component
@RequiredArgsConstructor
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

  private final AccessDeniedHandler bearerHeaders = new BearerTokenAccessDeniedHandler();

  private final ErrorResponseWriter errorResponseWriter;

  @Override
  public void handle(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
      throws IOException, ServletException {
    bearerHeaders.handle(request, response, ex);
    errorResponseWriter.write(request, response, HttpStatus.FORBIDDEN, "Access denied");
  }
}
