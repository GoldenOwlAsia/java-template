package com.goldenowl.springboottemplate.auth.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import com.goldenowl.springboottemplate.auth.service.OAuth2LoginCodeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class OAuth2LoginSuccessHandlerTest {

  private static final String REDIRECT = "http://localhost:3000/oauth2/callback";

  @Mock private OAuth2LoginCodeService codeService;

  @Mock private Authentication authentication;

  private MockHttpServletRequest request;

  private MockHttpServletResponse response;

  private OAuth2LoginSuccessHandler handler;

  @BeforeEach
  void setUp() {
    request = new MockHttpServletRequest();
    response = new MockHttpServletResponse();
    OAuth2Properties properties = new OAuth2Properties();
    properties.setRedirectUri(REDIRECT);
    handler = new OAuth2LoginSuccessHandler(codeService, properties);
    when(authentication.getName()).thenReturn("alice");
  }

  @Test
  void onAuthenticationSuccess_redirectsWithCodeAndNoTokens() throws Exception {
    when(codeService.issue("alice")).thenReturn("one-time-code");

    handler.onAuthenticationSuccess(request, response, authentication);

    assertEquals(REDIRECT + "?code=one-time-code", response.getRedirectedUrl());
    assertEquals("", response.getContentAsString());
  }

  @Test
  void onAuthenticationSuccess_invalidatesOAuthSession() throws Exception {
    MockHttpSession session = new MockHttpSession();
    request.setSession(session);
    when(codeService.issue("alice")).thenReturn("one-time-code");

    handler.onAuthenticationSuccess(request, response, authentication);

    assertTrue(session.isInvalid());
  }

  @Test
  void onAuthenticationSuccess_redirectsWithErrorWhenCodeCannotBeIssued() throws Exception {
    when(codeService.issue("alice")).thenThrow(new IllegalStateException("redis down"));

    handler.onAuthenticationSuccess(request, response, authentication);

    assertEquals(REDIRECT + "?error=server_error", response.getRedirectedUrl());
  }
}
