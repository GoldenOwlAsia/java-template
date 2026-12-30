package com.goldenowl.springboottemplate.auth.filter;

import com.goldenowl.springboottemplate.app.exception.ErrorResponseWriter;
import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects revoked access tokens. Runs after {@code BearerTokenAuthenticationFilter}
 * (SecurityConfig), so it reads the already-verified {@link Jwt} instead of parsing it again.
 */
@Component
@RequiredArgsConstructor
public class JwtBlacklistFilter extends OncePerRequestFilter {

  private final TokenBlacklistService tokenBlacklistService;

  private final ErrorResponseWriter errorResponseWriter;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication instanceof JwtAuthenticationToken jwtAuthentication
        && tokenBlacklistService.isAccessTokenBlacklisted(claimsOf(jwtAuthentication.getToken()))) {
      SecurityContextHolder.clearContext();
      errorResponseWriter.write(
          request, response, HttpStatus.UNAUTHORIZED, "Access token has been blacklisted");
      return;
    }
    filterChain.doFilter(request, response);
  }

  // The resource-server decoder only accepts access tokens (JwtConfig).
  private static TokenClaims claimsOf(Jwt jwt) {
    return new TokenClaims(
        jwt.getId(),
        jwt.getSubject(),
        JwtClaimConstant.ACCESS_TOKEN,
        jwt.getExpiresAt(),
        jwt.getClaimAsString(JwtClaimConstant.FAMILY_ID),
        null);
  }
}
