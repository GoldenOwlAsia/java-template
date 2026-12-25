package com.goldenowl.springboottemplate.auth.filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.app.exception.ErrorResponseWriter;
import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import jakarta.servlet.FilterChain;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class JwtBlacklistFilterTest {

  private static final Instant EXPIRES_AT = Instant.parse("2030-01-01T00:00:00Z");

  private static final TokenClaims ACCESS =
      new TokenClaims("jti", "alice", JwtClaimConstant.ACCESS_TOKEN, EXPIRES_AT);

  @Mock private TokenBlacklistService tokenBlacklistService;

  @Mock private FilterChain filterChain;

  private MockHttpServletRequest request;

  private MockHttpServletResponse response;

  private JwtBlacklistFilter filter;

  @BeforeEach
  void setUp() {
    request = new MockHttpServletRequest("GET", "/api/v1/articles");
    response = new MockHttpServletResponse();
    filter =
        new JwtBlacklistFilter(
            tokenBlacklistService, new ErrorResponseWriter(JsonMapper.builder().build()));
  }

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void doFilter_continuesWhenNotAuthenticated() throws Exception {
    filter.doFilterInternal(request, response, filterChain);

    verify(filterChain).doFilter(request, response);
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void doFilter_ignoresNonJwtAuthentication() throws Exception {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("alice", null, "ROLE_USER"));

    filter.doFilterInternal(request, response, filterChain);

    verify(filterChain).doFilter(request, response);
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void doFilter_continuesWhenTokenNotBlacklisted() throws Exception {
    authenticateWithJwt();
    when(tokenBlacklistService.isAccessTokenBlacklisted(ACCESS)).thenReturn(false);

    filter.doFilterInternal(request, response, filterChain);

    verify(filterChain).doFilter(request, response);
  }

  @Test
  void doFilter_rejectsBlacklistedAccessToken() throws Exception {
    authenticateWithJwt();
    when(tokenBlacklistService.isAccessTokenBlacklisted(ACCESS)).thenReturn(true);

    filter.doFilterInternal(request, response, filterChain);

    assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    assertTrue(response.getContentType().startsWith(MediaType.APPLICATION_JSON_VALUE));
    assertTrue(response.getContentAsString().contains("Access token has been blacklisted"));
    assertNull(SecurityContextHolder.getContext().getAuthentication());
    verify(filterChain, never()).doFilter(any(), any());
  }

  private static void authenticateWithJwt() {
    Jwt jwt =
        Jwt.withTokenValue("access")
            .header("alg", "HS256")
            .jti("jti")
            .subject("alice")
            .issuedAt(EXPIRES_AT.minusSeconds(900))
            .expiresAt(EXPIRES_AT)
            .build();
    SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
  }
}
