package com.goldenowl.springboottemplate.auth.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goldenowl.springboottemplate.app.config.TestSecurityConfig;
import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.app.exception.GlobalExceptionHandler;
import com.goldenowl.springboottemplate.auth.dto.LoginRequestDTO;
import com.goldenowl.springboottemplate.auth.dto.LoginResponseDTO;
import com.goldenowl.springboottemplate.auth.dto.RegistrationDTO;
import com.goldenowl.springboottemplate.auth.dto.TokenResponseDTO;
import com.goldenowl.springboottemplate.auth.service.AuthService;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(AuthController.class)
@ActiveProfiles(ProfileConstant.TEST)
@Import({TestSecurityConfig.class, GlobalExceptionHandler.class})
class AuthControllerTest {

  private static final String BASE = "/api/v1/auth";

  @Autowired private MockMvc mockMvc;

  @Autowired private JsonMapper jsonMapper;

  @MockitoBean private AuthService authService;

  // JwtBlacklistFilter is a Filter bean, so the MVC slice loads it.
  @MockitoBean private TokenBlacklistService tokenBlacklistService;

  @Test
  void login_returnsOk() throws Exception {
    LoginResponseDTO response =
        new LoginResponseDTO("admin", null, null, null, null, "access", "refresh");
    when(authService.login(any(LoginRequestDTO.class), eq("127.0.0.1"))).thenReturn(response);

    mockMvc
        .perform(
            post(BASE + "/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                {"username":"admin","password":"secret"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("admin"))
        .andExpect(jsonPath("$.token").value("access"));

    verify(authService).login(any(LoginRequestDTO.class), eq("127.0.0.1"));
  }

  @Test
  void login_rejectsBlankFields() throws Exception {
    mockMvc
        .perform(
            post(BASE + "/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                {"username":"","password":""}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Validation failed"));
  }

  /** Usernames are logged: a line break would let anyone forge log lines. */
  @ParameterizedTest
  @ValueSource(strings = {"bob\nERROR forged line", "bob\u001b[31m", "bob smith"})
  void login_rejectsUsernameThatCouldForgeLogs(String username) throws Exception {
    expectInvalidLoginUsername(username);
  }

  @Test
  void login_rejectsOversizedUsername() throws Exception {
    expectInvalidLoginUsername("u".repeat(255));
  }

  private void expectInvalidLoginUsername(String username) throws Exception {
    mockMvc
        .perform(
            post(BASE + "/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(new LoginRequestDTO(username, "secret"))))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.username").exists());

    verifyNoInteractions(authService);
  }

  @Test
  void logout_delegatesWithBearerToken() throws Exception {
    mockMvc
        .perform(
            post(BASE + "/logout")
                .header("Authorization", "Bearer access-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                        {"refreshToken":"refresh-token"}
                        """))
        .andExpect(status().isNoContent());

    verify(authService).logout("access-token", "refresh-token");
  }

  @Test
  void logout_requiresBearerAuthorization() throws Exception {
    mockMvc
        .perform(
            post(BASE + "/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                {"refreshToken":"refresh-token"}
                """))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Authorization Bearer token is required"));
  }

  @Test
  void refreshToken_returnsNewTokens() throws Exception {
    when(authService.refreshToken("refresh-token"))
        .thenReturn(new TokenResponseDTO("new-access", "new-refresh"));

    mockMvc
        .perform(
            post(BASE + "/refresh-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                {"refreshToken":"refresh-token"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").value("new-access"))
        .andExpect(jsonPath("$.refreshToken").value("new-refresh"));
  }

  @Test
  void exchangeOAuth2Code_returnsTokens() throws Exception {
    LoginResponseDTO response = new LoginResponseDTO(null, null, null, null, null, "access", null);
    when(authService.exchangeOAuth2Code("one-time")).thenReturn(response);

    mockMvc
        .perform(
            post(BASE + "/oauth2/token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"code":"one-time"}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.token").value("access"));
  }

  @Test
  void exchangeOAuth2Code_rejectsBlankCode() throws Exception {
    mockMvc
        .perform(
            post(BASE + "/oauth2/token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"code":""}
                    """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void signUp_returnsCreated() throws Exception {
    mockMvc
        .perform(
            post(BASE + "/sign-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(validRegistration())))
        .andExpect(status().isCreated());

    verify(authService).signup(any(RegistrationDTO.class), eq("127.0.0.1"));
  }

  @Test
  void verifyUser_takesTheTokenFromTheBody() throws Exception {
    mockMvc
        .perform(
            post(BASE + "/verification")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"token":"verify-token"}
                    """))
        .andExpect(status().isNoContent());

    verify(authService).verifyUserRegistration("verify-token");
  }

  @ParameterizedTest
  @CsvSource({
    "'Pass word1^(){}<>~+=', 201",
    "short1, 400",
    "onlyletters, 400",
    "12345678, 400",
    "Pässword1, 400"
  })
  void signUp_passwordPolicy(String password, int expectedStatus) throws Exception {
    RegistrationDTO dto = new RegistrationDTO("bob_user", password, "Bob", "bob@example.com");

    mockMvc
        .perform(
            post(BASE + "/sign-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dto)))
        .andExpect(status().is(expectedStatus));
  }

  @Test
  void signUp_rejectsUsernameLongerThan16() throws Exception {
    RegistrationDTO dto = registration("a".repeat(30) + "bcd", "bob@example.com");

    mockMvc
        .perform(
            post(BASE + "/sign-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dto)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.username").value("Username is not valid"));
  }

  @Test
  void signUp_acceptsLongTopLevelDomain() throws Exception {
    RegistrationDTO dto = registration("bob_user", "bob@example.technology");

    mockMvc
        .perform(
            post(BASE + "/sign-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dto)))
        .andExpect(status().isCreated());
  }

  @Test
  void signUp_rejectsEmailWithoutDomainDot() throws Exception {
    RegistrationDTO dto = registration("bob_user", "bob@localhost");

    mockMvc
        .perform(
            post(BASE + "/sign-up")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(dto)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.email").value("Email is not valid"));
  }

  @Test
  void refreshUserVerification_returnsNoContent() throws Exception {
    mockMvc
        .perform(post(BASE + "/refresh-user-verification").param("username", "bob_user"))
        .andExpect(status().isNoContent());

    verify(authService).refreshUserVerification("bob_user", "127.0.0.1");
  }

  @Test
  void refreshUserVerification_rejectsInvalidUsername() throws Exception {
    mockMvc
        .perform(post(BASE + "/refresh-user-verification").param("username", "Bob@evil"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.username").value("Username is not valid"));

    verifyNoInteractions(authService);
  }

  private static RegistrationDTO validRegistration() {
    return registration("bob_user", "bob@example.com");
  }

  private static RegistrationDTO registration(String username, String email) {
    return new RegistrationDTO(username, "Password1", "Bob", email);
  }
}
