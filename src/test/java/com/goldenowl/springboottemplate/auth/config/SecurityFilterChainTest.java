package com.goldenowl.springboottemplate.auth.config;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.app.filter.RequestIdFilter;
import com.goldenowl.springboottemplate.auth.JwtTestTokens;
import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.service.JwtService;
import com.goldenowl.springboottemplate.auth.service.JwtService.Session;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.goldenowl.springboottemplate.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Runs the real {@link SecurityConfig} chain, unlike the slice tests' TestSecurityConfig. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles(ProfileConstant.TEST)
class SecurityFilterChainTest {

  @Autowired private MockMvc mockMvc;

  @Autowired private JwtService jwtService;

  @Autowired private SecretKey jwtSecretKey;

  @Autowired private TokenBlacklistService tokenBlacklistService;

  @Autowired private UserRepository userRepository;

  /** Owner and thief both hold a refresh token; whoever refreshes second ends the session. */
  @Test
  void refreshTokenReuse_revokesEveryTokenOfTheSession() throws Exception {
    UserEntity victim =
        userRepository.save(
            UserEntity.builder()
                .username("reuse_victim")
                .email("reuse_victim@example.com")
                .name("Victim")
                .status(UserStatus.ACTIVE)
                .roles(new HashSet<>())
                .build());
    String copied =
        jwtService.generateRefreshToken(victim, Session.start(Instant.now()), Duration.ofDays(1));

    String rotated =
        refresh(copied).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    String newAccess = JsonPath.read(rotated, "$.accessToken");
    String newRefresh = JsonPath.read(rotated, "$.refreshToken");

    refresh(copied)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Refresh token reuse detected, session revoked"));
    refresh(newRefresh).andExpect(status().isUnauthorized());
    mockMvc
        .perform(
            get("/api/v1/users/reuse_victim")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccess))
        .andExpect(status().isUnauthorized());
  }

  private ResultActions refresh(String refreshToken) throws Exception {
    return mockMvc.perform(
        post("/api/v1/auth/refresh-token")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
  }

  @Test
  void blacklistedAccessToken_isRejectedAfterVerification() throws Exception {
    String access = jwtService.generateToken(user("alice"), newSession(), Duration.ofMinutes(5));
    tokenBlacklistService.blacklist(jwtService.parse(access).orElseThrow());

    mockMvc
        .perform(get("/api/v1/users/alice").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Access token has been blacklisted"));
  }

  /** Otherwise anyone could fill the memory with sessions. */
  @Test
  void unauthenticatedRequest_opensNoSession() throws Exception {
    mockMvc
        .perform(get("/api/v1/users/alice"))
        .andExpect(status().isUnauthorized())
        .andExpect(result -> assertNull(result.getRequest().getSession(false)));
  }

  @Test
  void apiDocs_areOffUnlessAProfileTurnsThemOn() throws Exception {
    mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
    mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
  }

  @Test
  void googleLogin_sendsStateAndPkceChallenge() throws Exception {
    mockMvc
        .perform(get("/oauth2/authorization/google"))
        .andExpect(status().is3xxRedirection())
        .andExpect(
            header()
                .string(
                    HttpHeaders.LOCATION,
                    allOf(containsString("state="), containsString("code_challenge="))));
  }

  @Test
  void invalidRefreshToken_returns401() throws Exception {
    refresh("garbage")
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.message").value("Invalid or expired refresh token"));
  }

  @Test
  void actuatorOnApiPort_isNotPublic() throws Exception {
    mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
  }

  @Test
  void missingToken_returnsJsonErrorEvenForBrowsers() throws Exception {
    mockMvc
        .perform(
            get("/api/v1/users/alice").accept(MediaType.TEXT_HTML).header("X-Request-Id", "r-1"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
        .andExpect(jsonPath("$.status").value(401))
        .andExpect(jsonPath("$.message").value("Authentication required"))
        .andExpect(jsonPath("$.path").value("/api/v1/users/alice"))
        .andExpect(jsonPath("$.requestId").value("r-1"));
  }

  @Test
  void invalidToken_returnsJsonError() throws Exception {
    mockMvc
        .perform(get("/api/v1/users/alice").header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("invalid_token")))
        .andExpect(jsonPath("$.message").value("Invalid or expired access token"));
  }

  @Test
  void urlLevelDenial_returnsJsonForbidden() throws Exception {
    String access = jwtService.generateToken(user("alice"), newSession(), Duration.ofMinutes(5));

    mockMvc
        .perform(get("/actuator/prometheus").header(HttpHeaders.AUTHORIZATION, "Bearer " + access))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403))
        .andExpect(jsonPath("$.message").value("Access denied"));
  }

  @Test
  void requestId_isGeneratedOrEchoed() throws Exception {
    mockMvc
        .perform(get("/api/v1/users/alice"))
        .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern("[0-9a-f-]{36}")));

    mockMvc
        .perform(get("/api/v1/users/alice").header(RequestIdFilter.HEADER, "abc-123"))
        .andExpect(header().string(RequestIdFilter.HEADER, "abc-123"));

    // Unsafe ids (log injection) are replaced, not echoed.
    mockMvc
        .perform(get("/api/v1/users/alice").header(RequestIdFilter.HEADER, "evil\nINFO fake"))
        .andExpect(header().string(RequestIdFilter.HEADER, matchesPattern("[0-9a-f-]{36}")));
  }

  @Test
  void logout_acceptsExpiredAccessToken() throws Exception {
    UserEntity alice = user("alice");
    Session session = newSession();
    String expiredAccess = expiredAccessToken(session);
    String refresh = jwtService.generateRefreshToken(alice, session, Duration.ofDays(1));

    mockMvc
        .perform(
            post("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredAccess)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refresh + "\"}"))
        .andExpect(status().isNoContent());
  }

  @Test
  void protectedEndpoint_stillRejectsExpiredAccessToken() throws Exception {
    String expiredAccess = expiredAccessToken(newSession());

    mockMvc
        .perform(
            get("/api/v1/users/alice").header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredAccess))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void sessionSecurityContext_doesNotAuthenticate() throws Exception {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute(
        HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
        new SecurityContextImpl(new TestingAuthenticationToken("alice", null, "ROLE_USER")));

    mockMvc
        .perform(get("/api/v1/users/alice").session(session))
        .andExpect(status().isUnauthorized());
  }

  /** Valid but for its age; two minutes is past the 60 seconds the Bearer decoder allows. */
  private String expiredAccessToken(Session session) {
    long expiry = Instant.now().minus(Duration.ofMinutes(2)).getEpochSecond();
    return JwtTestTokens.sign(
        jwtSecretKey,
        Map.of(
            "jti",
            UUID.randomUUID().toString(),
            "sub",
            "alice",
            JwtClaimConstant.TOKEN_TYPE,
            JwtClaimConstant.ACCESS_TOKEN,
            JwtClaimConstant.FAMILY_ID,
            session.familyId(),
            "iat",
            expiry - 300,
            "exp",
            expiry));
  }

  /** One per test: logout revokes its session, which must not leak into other tests. */
  private static Session newSession() {
    return Session.start(Instant.now());
  }

  private static UserEntity user(String username) {
    UserEntity user = new UserEntity();
    user.setUsername(username);
    user.setRoles(new HashSet<>());
    return user;
  }
}
