package com.goldenowl.springboottemplate.app.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.goldenowl.springboottemplate.app.utils.ExceptionHandlerUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler(false))
            .build();
  }

  @Test
  void missingRequestParam_returns400() throws Exception {
    mockMvc
        .perform(post("/probe/param"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.path").value("/probe/param"));
  }

  @Test
  void typeMismatch_returns400() throws Exception {
    mockMvc.perform(get("/probe/number/abc")).andExpect(status().isBadRequest());
  }

  @Test
  void wrongMethod_returns405WithAllowHeader() throws Exception {
    mockMvc
        .perform(get("/probe/param"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(header().exists("Allow"))
        .andExpect(jsonPath("$.status").value(405));
  }

  @Test
  void unknownRoute_returns404() throws Exception {
    mockMvc
        .perform(get("/probe/missing"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  void responseStatusException_keepsStatusAndReason() throws Exception {
    mockMvc
        .perform(get("/probe/gone"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Key not found"));
  }

  @Test
  void unexpectedException_stillReturns500() throws Exception {
    mockMvc
        .perform(get("/probe/boom"))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.status").value(500));
  }

  @Test
  void dataIntegrityViolation_returns409WithoutSqlDetails() throws Exception {
    mockMvc
        .perform(get("/probe/duplicate"))
        .andExpect(status().isConflict())
        .andExpect(
            jsonPath("$.message")
                .value("Request conflicts with the current state of the resource"));
  }

  @Test
  void tooManyRequests_returns429() throws Exception {
    mockMvc
        .perform(get("/probe/throttled"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().string("Retry-After", "90"));
  }

  @Test
  void loginNotValid_returns401() throws Exception {
    mockMvc.perform(get("/probe/login")).andExpect(status().isUnauthorized());
  }

  @Test
  void invalidToken_returns401() throws Exception {
    mockMvc.perform(get("/probe/token")).andExpect(status().isUnauthorized());
  }

  @Test
  void invalidRequest_returns400() throws Exception {
    mockMvc
        .perform(get("/probe/invalid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("bad sort"));
  }

  @Test
  void illegalArgument_isTreatedAsServerError() throws Exception {
    mockMvc.perform(get("/probe/illegal")).andExpect(status().isInternalServerError());
  }

  @Test
  void log_hasTheRouteInsteadOfTheRealPath() throws Exception {
    String log = errorLogOf(get("/probe/secret/raw-token"));

    assertTrue(log.contains("/probe/secret/{token}"), log);
    assertFalse(log.contains("raw-token"), log);
  }

  @Test
  void log_hidesTheUrlOfAnUnknownRoute() throws Exception {
    String log = errorLogOf(get("/probe/secret/raw-token/"));

    assertTrue(log.contains("404"), log);
    assertFalse(log.contains("raw-token"), log);
  }

  @Test
  void log_namesInvalidFieldsWithoutTheirValues() throws Exception {
    String log =
        errorLogOf(
            post("/probe/credentials")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"hunter2\"}"));

    assertTrue(log.contains("[password]"), log);
    assertFalse(log.contains("hunter2"), log);
  }

  /** The JSON parser quotes the text it could not read. */
  @Test
  void log_hidesAnUnreadableBody() throws Exception {
    String log =
        errorLogOf(
            post("/probe/credentials")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":hunter2}"));

    assertTrue(log.contains("Malformed request body"), log);
    assertFalse(log.contains("hunter2"), log);
  }

  private String errorLogOf(RequestBuilder request) throws Exception {
    Logger logger = (Logger) LoggerFactory.getLogger(ExceptionHandlerUtils.class);
    ListAppender<ILoggingEvent> logs = new ListAppender<>();
    logs.start();
    logger.addAppender(logs);
    try {
      mockMvc.perform(request);
    } finally {
      logger.detachAppender(logs);
    }
    assertEquals(1, logs.list.size());
    return logs.list.getFirst().getFormattedMessage();
  }

  record Credentials(@Size(min = 8) String password) {}

  @RestController
  static class ProbeController {

    @GetMapping("/probe/secret/{token}")
    void secret(@PathVariable String token) {
      throw new IllegalStateException("boom");
    }

    @PostMapping("/probe/credentials")
    void credentials(@Valid @RequestBody Credentials credentials) {}

    @GetMapping("/probe/login")
    void login() {
      throw new LoginNotValidException("Invalid username or password");
    }

    @GetMapping("/probe/token")
    void token() {
      throw new InvalidTokenException("Invalid or expired refresh token");
    }

    @GetMapping("/probe/invalid")
    void invalid() {
      throw new InvalidRequestException("bad sort");
    }

    @GetMapping("/probe/illegal")
    void illegal() {
      throw new IllegalArgumentException("bug");
    }

    @GetMapping("/probe/duplicate")
    void duplicate() {
      throw new DataIntegrityViolationException("duplicate key uq_go_user_email_active");
    }

    @GetMapping("/probe/throttled")
    void throttled() {
      throw new TooManyRequestsException("slow down", Duration.ofSeconds(90));
    }

    @PostMapping("/probe/param")
    void param(@RequestParam String username) {}

    @GetMapping("/probe/number/{id}")
    void number(@PathVariable Long id) {}

    @GetMapping("/probe/gone")
    void gone() {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Key not found");
    }

    @GetMapping("/probe/boom")
    void boom() {
      throw new IllegalStateException("boom");
    }
  }
}
