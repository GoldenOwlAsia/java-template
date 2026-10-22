package com.goldenowl.springboottemplate.app.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ProbeController())
            .setControllerAdvice(new GlobalExceptionHandler(new MockEnvironment()))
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

  @RestController
  static class ProbeController {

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
