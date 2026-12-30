package com.goldenowl.springboottemplate.auth.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;

class OAuth2LoginFailureHandlerTest {

  private MockHttpServletResponse response;

  private OAuth2LoginFailureHandler handler;

  @BeforeEach
  void setUp() {
    response = new MockHttpServletResponse();
    OAuth2Properties properties = new OAuth2Properties();
    properties.setRedirectUri("http://localhost:3000/oauth2/callback");
    handler = new OAuth2LoginFailureHandler(properties);
  }

  @Test
  void onAuthenticationFailure_redirectsWithError() throws Exception {
    handler.onAuthenticationFailure(
        new MockHttpServletRequest(), response, new BadCredentialsException("bad"));

    assertEquals(
        "http://localhost:3000/oauth2/callback?error=oauth2_failed", response.getRedirectedUrl());
  }
}
