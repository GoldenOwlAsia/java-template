package com.goldenowl.springboottemplate.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.app.exception.SignUpNotValidException;
import com.goldenowl.springboottemplate.app.filter.RequestIdFilter;
import com.goldenowl.springboottemplate.auth.service.AuthService;
import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.SentryOptions;
import java.io.StringWriter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Real Sentry setup from application.yml; events are captured just before sending, never sent. */
@SpringBootTest(properties = "sentry.dsn=http://key@localhost:1/1")
@AutoConfigureMockMvc
@ActiveProfiles(ProfileConstant.TEST)
@DirtiesContext
class SentryReportingTest {

  private static final List<SentryEvent> EVENTS = new CopyOnWriteArrayList<>();

  @Autowired private MockMvc mockMvc;

  @MockitoBean private AuthService authService;

  @BeforeEach
  void clearEvents() {
    EVENTS.clear();
  }

  /** Sentry is static: switch it off for the tests that run after this class. */
  @AfterAll
  static void closeSentry() {
    Sentry.close();
  }

  @Test
  void serverError_isReportedWithRequestIdAndRoute() throws Exception {
    failVerificationWith(new IllegalStateException("db down"));

    verifyWithToken("raw-token").andExpect(status().isInternalServerError());

    assertEquals(1, EVENTS.size());
    SentryEvent event = EVENTS.getFirst();
    assertEquals("req-1", event.getTag("requestId"));
    assertEquals("POST /api/v1/auth/verification", event.getTransaction());
    assertTrue(json(event).contains("db down"));
  }

  @Test
  void serverError_leaksNoTokenUsernameOrCredential() throws Exception {
    failVerificationWith(new IllegalStateException("db down"));

    verifyWithToken("raw-token").andExpect(status().isInternalServerError());

    String json = json(EVENTS.getFirst());
    assertFalse(json.contains("raw-token"), json);
    assertFalse(json.contains("bob_user"), json);
    assertFalse(json.contains("secret-jwt"), json);
    assertFalse(json.contains("secret-cookie"), json);
  }

  @Test
  void clientError_isNotReported() throws Exception {
    failVerificationWith(new SignUpNotValidException("Token is not valid"));

    verifyWithToken("raw-token").andExpect(status().isBadRequest());

    assertTrue(EVENTS.isEmpty());
  }

  private void failVerificationWith(RuntimeException ex) {
    doThrow(ex).when(authService).verifyUserRegistration(any());
  }

  private ResultActions verifyWithToken(String token) throws Exception {
    return mockMvc.perform(
        post("/api/v1/auth/verification?token={token}&username=bob_user", token)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"" + token + "\"}")
            .header(RequestIdFilter.HEADER, "req-1")
            .header(HttpHeaders.AUTHORIZATION, "Bearer secret-jwt")
            .header(HttpHeaders.COOKIE, "session=secret-cookie"));
  }

  private static String json(SentryEvent event) throws Exception {
    StringWriter writer = new StringWriter();
    Sentry.getCurrentScopes().getOptions().getSerializer().serialize(event, writer);
    return writer.toString();
  }

  @TestConfiguration
  static class CaptureConfig {

    @Bean
    SentryOptions.BeforeSendCallback captureInsteadOfSending() {
      return (event, hint) -> {
        EVENTS.add(event);
        return null;
      };
    }
  }
}
