package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.app.exception.BlacklistedTokenException;
import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.app.exception.LoginNotValidException;
import com.goldenowl.springboottemplate.app.exception.ResourceAlreadyExistsException;
import com.goldenowl.springboottemplate.app.exception.SignUpNotValidException;
import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import com.goldenowl.springboottemplate.auth.constant.JwtClaimConstant;
import com.goldenowl.springboottemplate.auth.dto.LoginRequestDTO;
import com.goldenowl.springboottemplate.auth.dto.LoginResponseDTO;
import com.goldenowl.springboottemplate.auth.dto.RegistrationDTO;
import com.goldenowl.springboottemplate.auth.dto.TokenResponseDTO;
import com.goldenowl.springboottemplate.auth.mapper.AuthMapper;
import com.goldenowl.springboottemplate.auth.properties.JwtProperties;
import com.goldenowl.springboottemplate.auth.service.AuthRateLimiter;
import com.goldenowl.springboottemplate.auth.service.JwtService;
import com.goldenowl.springboottemplate.auth.service.JwtService.Session;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.auth.service.OAuth2LoginCodeService;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import com.goldenowl.springboottemplate.auth.utils.SecureTokenUtils;
import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.RoleName;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.goldenowl.springboottemplate.user.event.VerificationMailEvent;
import com.goldenowl.springboottemplate.user.event.WelcomeMailEvent;
import com.goldenowl.springboottemplate.user.repository.UserRepository;
import com.goldenowl.springboottemplate.user.service.RoleService;
import com.goldenowl.springboottemplate.user.service.UserService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

  private static final String TOKEN_HASH = SecureTokenUtils.sha256Hex("token");

  private static final String IP = "203.0.113.7";

  private static final Instant NOW_INSTANT = Instant.parse("2026-01-01T00:00:00Z");

  private static final LocalDateTime NOW = LocalDateTime.ofInstant(NOW_INSTANT, ZoneOffset.UTC);

  private static final TokenClaims ACCESS =
      new TokenClaims("access-jti", "admin", JwtClaimConstant.ACCESS_TOKEN, NOW_INSTANT);

  /** Issued before sessions existed: no family, no auth_time. */
  private static final TokenClaims REFRESH =
      new TokenClaims("refresh-jti", "admin", JwtClaimConstant.REFRESH_TOKEN, NOW_INSTANT);

  private static final Instant LOGIN_TIME = NOW_INSTANT.minus(Duration.ofDays(1));

  private static final TokenClaims SESSION_REFRESH =
      new TokenClaims(
          "refresh-jti",
          "admin",
          JwtClaimConstant.REFRESH_TOKEN,
          NOW_INSTANT.plus(Duration.ofDays(6)),
          "family-1",
          LOGIN_TIME);

  @Mock private AuthMapper authMapper;

  @Mock private UserRepository userRepository;

  @Mock private UserService userService;

  @Mock private RoleService roleService;

  @Mock private PasswordEncoder passwordEncoder;

  private final JwtProperties jwtProperties = jwtProperties();

  @Mock private JwtService jwtService;

  @Mock private TokenBlacklistService tokenBlacklistService;

  @Mock private AuthRateLimiter authRateLimiter;

  @Mock private OAuth2LoginCodeService oauth2LoginCodeService;

  @Mock private ApplicationEventPublisher eventPublisher;

  private AuthServiceImpl authService;

  private UserEntity activeUser;

  @BeforeEach
  void setUp() {
    authService =
        new AuthServiceImpl(
            authMapper,
            userRepository,
            userService,
            roleService,
            passwordEncoder,
            jwtProperties,
            jwtService,
            tokenBlacklistService,
            authRateLimiter,
            oauth2LoginCodeService,
            eventPublisher,
            Clock.fixed(NOW_INSTANT, ZoneOffset.UTC));
    activeUser =
        UserEntity.builder()
            .username("admin")
            .password("encoded")
            .email("admin@example.com")
            .name("Admin")
            .status(UserStatus.ACTIVE)
            .build();
  }

  @Test
  void login_returnsTokensForActiveUser() {
    LoginResponseDTO mapped = loginResponse("access", "refresh");
    when(userService.findActiveUser("admin")).thenReturn(Optional.of(activeUser));
    when(passwordEncoder.matches("secret", "encoded")).thenReturn(true);
    ArgumentCaptor<Session> session = ArgumentCaptor.forClass(Session.class);
    when(jwtService.generateToken(eq(activeUser), session.capture(), eq(Duration.ofMinutes(15))))
        .thenReturn("access");
    when(jwtService.generateRefreshToken(
            eq(activeUser), any(Session.class), eq(Duration.ofDays(7))))
        .thenReturn("refresh");
    when(authMapper.mapToLoginResponseDTO(activeUser, "access", "refresh")).thenReturn(mapped);

    LoginResponseDTO response = authService.login(loginRequest("admin", "secret"), IP);

    assertEquals(mapped, response);
    assertEquals(NOW_INSTANT, session.getValue().authTime());
    verify(authRateLimiter).recordLoginSuccess("admin", IP);
  }

  @Test
  void login_rejectsWhenTooManyAttempts() {
    doThrow(new TooManyRequestsException("slow down", Duration.ofMinutes(5)))
        .when(authRateLimiter)
        .acquireLogin("admin", IP);

    assertThrows(
        TooManyRequestsException.class,
        () -> authService.login(loginRequest("admin", "secret"), IP));
    verifyNoInteractions(userService, passwordEncoder, jwtService);
  }

  @Test
  void login_rejectsUnknownUsernameAfterHashing() {
    when(userService.findActiveUser("missing")).thenReturn(Optional.empty());

    assertThrows(
        LoginNotValidException.class,
        () -> authService.login(loginRequest("missing", "secret"), IP));
    // Still hashes once, so unknown and known usernames take the same time.
    verify(passwordEncoder).matches(eq("secret"), anyString());
    verifyNoInteractions(jwtService);
    verify(authRateLimiter).acquireLogin("missing", IP);
    verify(authRateLimiter, never()).recordLoginSuccess(anyString(), anyString());
  }

  @Test
  void login_rejectsUserWithoutPassword() {
    activeUser.setPassword(null);
    when(userService.findActiveUser("admin")).thenReturn(Optional.of(activeUser));

    assertThrows(
        LoginNotValidException.class, () -> authService.login(loginRequest("admin", "secret"), IP));
  }

  @Test
  void login_rejectsWrongPassword() {
    when(userService.findActiveUser("admin")).thenReturn(Optional.of(activeUser));
    when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);

    assertThrows(
        LoginNotValidException.class, () -> authService.login(loginRequest("admin", "wrong"), IP));
    verify(authRateLimiter).acquireLogin("admin", IP);
    verify(authRateLimiter, never()).recordLoginSuccess(anyString(), anyString());
  }

  @Test
  void logout_blacklistsAccessAndRefreshTokens() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(REFRESH));
    when(jwtService.parse("access")).thenReturn(Optional.of(ACCESS));

    authService.logout("access", "refresh");

    verify(tokenBlacklistService).blacklist(ACCESS);
    verify(tokenBlacklistService).revokeFamily("refresh-jti", Duration.ofDays(7));
  }

  @Test
  void logout_allowsExpiredAccessToken() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(REFRESH));
    when(jwtService.parse("expired-access")).thenReturn(Optional.empty());

    authService.logout("expired-access", "refresh");

    verify(tokenBlacklistService).revokeFamily("refresh-jti", Duration.ofDays(7));
    verify(tokenBlacklistService, never()).blacklist(any());
  }

  @Test
  void logout_rejectsAccessTokenPassedAsRefreshToken() {
    when(jwtService.parse("access")).thenReturn(Optional.of(ACCESS));

    assertThrows(InvalidTokenException.class, () -> authService.logout("access", "access"));
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void logout_rejectsTokensOfDifferentUsers() {
    TokenClaims aliceAccess =
        new TokenClaims("a", "alice", JwtClaimConstant.ACCESS_TOKEN, NOW_INSTANT);
    when(jwtService.parse("refresh")).thenReturn(Optional.of(REFRESH));
    when(jwtService.parse("access")).thenReturn(Optional.of(aliceAccess));

    assertThrows(InvalidTokenException.class, () -> authService.logout("access", "refresh"));
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void refreshToken_rejectsInvalidToken() {
    when(jwtService.parse("bad")).thenReturn(Optional.empty());

    assertThrows(InvalidTokenException.class, () -> authService.refreshToken("bad"));
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void refreshToken_reuseRevokesWholeSession() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(SESSION_REFRESH));
    when(tokenBlacklistService.tryConsumeRefreshToken(SESSION_REFRESH)).thenReturn(false);

    assertThrows(BlacklistedTokenException.class, () -> authService.refreshToken("refresh"));
    verify(tokenBlacklistService).revokeFamily("family-1", Duration.ofDays(7));
    verifyNoInteractions(userService);
  }

  @Test
  void refreshToken_rejectsRevokedSessionWithoutConsuming() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(SESSION_REFRESH));
    when(tokenBlacklistService.isFamilyRevoked("family-1")).thenReturn(true);

    assertThrows(BlacklistedTokenException.class, () -> authService.refreshToken("refresh"));
    verify(tokenBlacklistService, never()).tryConsumeRefreshToken(any());
  }

  @Test
  void refreshToken_rejectsSessionOlderThanMaxAge() {
    TokenClaims stale =
        new TokenClaims(
            "jti",
            "admin",
            JwtClaimConstant.REFRESH_TOKEN,
            NOW_INSTANT.plusSeconds(60),
            "family-1",
            NOW_INSTANT.minus(Duration.ofDays(30)));
    when(jwtService.parse("refresh")).thenReturn(Optional.of(stale));

    assertThrows(InvalidTokenException.class, () -> authService.refreshToken("refresh"));
    verifyNoInteractions(tokenBlacklistService, userService);
  }

  /** Redis down must not be mistaken for a stolen token. */
  @Test
  void refreshToken_storeDownRejectsWithoutRevokingTheSession() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(SESSION_REFRESH));
    when(tokenBlacklistService.tryConsumeRefreshToken(SESSION_REFRESH))
        .thenThrow(new InvalidTokenException("Session could not be verified, log in again"));

    assertThrows(InvalidTokenException.class, () -> authService.refreshToken("refresh"));
    verify(tokenBlacklistService, never()).revokeFamily(anyString(), any());
    verifyNoInteractions(userService);
  }

  @Test
  void refreshToken_rejectsDeletedOrInactiveUser() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(SESSION_REFRESH));
    when(tokenBlacklistService.tryConsumeRefreshToken(SESSION_REFRESH)).thenReturn(true);
    when(userService.findActiveUser("admin")).thenReturn(Optional.empty());

    assertThrows(BlacklistedTokenException.class, () -> authService.refreshToken("refresh"));
    verify(jwtService, never()).generateToken(any(), any(), any());
  }

  @Test
  void refreshToken_rotatesWithinSameSession() {
    Session session = new Session("family-1", LOGIN_TIME);
    when(jwtService.parse("refresh")).thenReturn(Optional.of(SESSION_REFRESH));
    when(tokenBlacklistService.tryConsumeRefreshToken(SESSION_REFRESH)).thenReturn(true);
    when(userService.findActiveUser("admin")).thenReturn(Optional.of(activeUser));
    when(jwtService.generateToken(activeUser, session, Duration.ofMinutes(15)))
        .thenReturn("new-access");
    when(jwtService.generateRefreshToken(activeUser, session, Duration.ofDays(7)))
        .thenReturn("new-refresh");

    TokenResponseDTO response = authService.refreshToken("refresh");

    assertEquals(new TokenResponseDTO("new-access", "new-refresh"), response);
    verify(tokenBlacklistService, never()).revokeFamily(anyString(), any());
  }

  @Test
  void refreshToken_capsNewTokensAtSessionEnd() {
    // Logged in 29 days and 23 hours ago: one hour of the 30-day session is left.
    Instant loginTime = NOW_INSTANT.minus(Duration.ofDays(30)).plus(Duration.ofHours(1));
    TokenClaims late =
        new TokenClaims(
            "jti",
            "admin",
            JwtClaimConstant.REFRESH_TOKEN,
            NOW_INSTANT.plusSeconds(60),
            "family-1",
            loginTime);
    Session session = new Session("family-1", loginTime);
    when(jwtService.parse("refresh")).thenReturn(Optional.of(late));
    when(tokenBlacklistService.tryConsumeRefreshToken(late)).thenReturn(true);
    when(userService.findActiveUser("admin")).thenReturn(Optional.of(activeUser));

    authService.refreshToken("refresh");

    verify(jwtService).generateToken(activeUser, session, Duration.ofMinutes(15));
    verify(jwtService).generateRefreshToken(activeUser, session, Duration.ofHours(1));
  }

  @Test
  void refreshToken_legacyTokenStartsSessionNow() {
    when(jwtService.parse("refresh")).thenReturn(Optional.of(REFRESH));
    when(tokenBlacklistService.tryConsumeRefreshToken(REFRESH)).thenReturn(true);
    when(userService.findActiveUser("admin")).thenReturn(Optional.of(activeUser));

    authService.refreshToken("refresh");

    verify(jwtService)
        .generateRefreshToken(
            activeUser, new Session("refresh-jti", NOW_INSTANT), Duration.ofDays(7));
  }

  @Test
  void exchangeOAuth2Code_returnsTokensForCodeOwner() {
    LoginResponseDTO mapped = loginResponse("access", null);
    when(oauth2LoginCodeService.consume("code")).thenReturn(Optional.of("admin"));
    when(userService.getUserByUsername("admin")).thenReturn(activeUser);
    when(jwtService.generateToken(any(), any(), any())).thenReturn("access");
    when(authMapper.mapToLoginResponseDTO(activeUser, "access", null)).thenReturn(mapped);

    assertEquals(mapped, authService.exchangeOAuth2Code("code"));
  }

  @Test
  void exchangeOAuth2Code_rejectsUnknownOrUsedCode() {
    when(oauth2LoginCodeService.consume("code")).thenReturn(Optional.empty());

    assertThrows(InvalidTokenException.class, () -> authService.exchangeOAuth2Code("code"));
    verifyNoInteractions(jwtService);
  }

  @Test
  void signup_rejectsExistingUsername() {
    RegistrationDTO dto = registration("bob", "bob@example.com");
    when(userRepository.existsByUsername("bob")).thenReturn(true);

    assertThrows(ResourceAlreadyExistsException.class, () -> authService.signup(dto, IP));
    verify(userRepository, never()).save(any());
  }

  @Test
  void signup_rejectsExistingEmail() {
    RegistrationDTO dto = registration("bob", "bob@example.com");
    when(userRepository.existsByUsername("bob")).thenReturn(false);
    when(userRepository.existsByEmailIgnoreCase("bob@example.com")).thenReturn(true);

    assertThrows(ResourceAlreadyExistsException.class, () -> authService.signup(dto, IP));
    verify(userRepository, never()).save(any());
  }

  @Test
  void signup_persistsPendingUserAndPublishesVerificationMail() {
    RegistrationDTO dto = registration("bob", "bob@example.com");
    when(userRepository.existsByUsername("bob")).thenReturn(false);
    when(userRepository.existsByEmailIgnoreCase("bob@example.com")).thenReturn(false);
    when(authMapper.mapToEntity(eq(dto), any(UserEntity.class))).thenReturn(new UserEntity());
    when(passwordEncoder.encode("Password1")).thenReturn("encoded-pass");

    authService.signup(dto, IP);

    ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
    verify(userRepository).save(captor.capture());
    UserEntity saved = captor.getValue();
    assertEquals(UserStatus.PENDING, saved.getStatus());
    assertEquals("encoded-pass", saved.getPassword());
    assertEquals("bob@example.com", saved.getEmail());
    assertEquals(NOW.plusHours(24), saved.getExpiredVerificationTokenDate());
    ArgumentCaptor<VerificationMailEvent> event =
        ArgumentCaptor.forClass(VerificationMailEvent.class);
    verify(eventPublisher).publishEvent(event.capture());
    String mailedToken = event.getValue().mail().verifyToken();
    assertEquals(SecureTokenUtils.sha256Hex(mailedToken), saved.getVerificationTokenHash());
    assertNotEquals(mailedToken, saved.getVerificationTokenHash());
  }

  @Test
  void signup_normalizesEmailBeforeDuplicateCheck() {
    RegistrationDTO dto = registration("bob", " Bob@Example.COM ");
    when(userRepository.existsByUsername("bob")).thenReturn(false);
    when(userRepository.existsByEmailIgnoreCase("bob@example.com")).thenReturn(true);

    assertThrows(ResourceAlreadyExistsException.class, () -> authService.signup(dto, IP));
  }

  @Test
  void verifyUserRegistration_rejectsUnknownToken() {
    when(userRepository.findByVerificationTokenHashAndStatus(TOKEN_HASH, UserStatus.PENDING))
        .thenReturn(Optional.empty());

    assertThrows(SignUpNotValidException.class, () -> authService.verifyUserRegistration("token"));
  }

  @Test
  void verifyUserRegistration_rejectsNullExpiry() {
    when(userRepository.findByVerificationTokenHashAndStatus(TOKEN_HASH, UserStatus.PENDING))
        .thenReturn(Optional.of(pendingUser(null)));

    assertThrows(SignUpNotValidException.class, () -> authService.verifyUserRegistration("token"));
  }

  @Test
  void verifyUserRegistration_rejectsExpiredToken() {
    when(userRepository.findByVerificationTokenHashAndStatus(TOKEN_HASH, UserStatus.PENDING))
        .thenReturn(Optional.of(pendingUser(NOW.minusMinutes(1))));

    assertThrows(SignUpNotValidException.class, () -> authService.verifyUserRegistration("token"));
  }

  @Test
  void verifyUserRegistration_activatesUserAndSendsWelcomeMail() {
    UserEntity pending = pendingUser(NOW.plusMinutes(10));
    RoleEntity userRole = new RoleEntity();
    userRole.setName("USER");
    when(userRepository.findByVerificationTokenHashAndStatus(TOKEN_HASH, UserStatus.PENDING))
        .thenReturn(Optional.of(pending));
    when(roleService.getRole(RoleName.USER)).thenReturn(userRole);

    authService.verifyUserRegistration("token");

    assertEquals(UserStatus.ACTIVE, pending.getStatus());
    assertNull(pending.getVerificationTokenHash());
    assertNull(pending.getExpiredVerificationTokenDate());
    assertTrue(pending.getRoles().contains(userRole));
    verify(userRepository).save(pending);
    verify(eventPublisher).publishEvent(any(WelcomeMailEvent.class));
  }

  @Test
  void refreshUserVerification_rejectsWhenTooManyRequests() {
    doThrow(new TooManyRequestsException("slow down", Duration.ofMinutes(5)))
        .when(authRateLimiter)
        .acquireVerificationResend("bob", IP);

    assertThrows(
        TooManyRequestsException.class, () -> authService.refreshUserVerification("bob", IP));
    verifyNoInteractions(userRepository);
  }

  @Test
  void refreshUserVerification_ignoresUnknownUsername() {
    when(userRepository.findByUsernameAndStatus("ghost", UserStatus.PENDING))
        .thenReturn(Optional.empty());

    authService.refreshUserVerification("ghost", IP);

    verify(userRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest
  @ValueSource(longs = {5, -1}) // still valid, expired
  void refreshUserVerification_alwaysIssuesAndMailsNewToken(long minutesLeft) {
    UserEntity pending = pendingUser(NOW.plusMinutes(minutesLeft));
    when(userRepository.findByUsernameAndStatus("bob", UserStatus.PENDING))
        .thenReturn(Optional.of(pending));

    authService.refreshUserVerification("bob", IP);

    verify(userRepository).save(pending);
    assertNotEquals(TOKEN_HASH, pending.getVerificationTokenHash());
    assertEquals(NOW.plusHours(24), pending.getExpiredVerificationTokenDate());
    ArgumentCaptor<VerificationMailEvent> event =
        ArgumentCaptor.forClass(VerificationMailEvent.class);
    verify(eventPublisher).publishEvent(event.capture());
    assertEquals(
        pending.getVerificationTokenHash(),
        SecureTokenUtils.sha256Hex(event.getValue().mail().verifyToken()));
  }

  private static JwtProperties jwtProperties() {
    JwtProperties properties = new JwtProperties();
    properties.setTokenExp(Duration.ofMinutes(15));
    properties.setRefreshTokenExp(Duration.ofDays(7));
    properties.setSessionMaxAge(Duration.ofDays(30));
    return properties;
  }

  private static LoginRequestDTO loginRequest(String username, String password) {
    return new LoginRequestDTO(username, password);
  }

  private static LoginResponseDTO loginResponse(String token, String refreshToken) {
    return new LoginResponseDTO(
        "admin", "admin@example.com", "Admin", null, List.of(), token, refreshToken);
  }

  private static RegistrationDTO registration(String username, String email) {
    return new RegistrationDTO(username, "Password1", "Bob", email);
  }

  private static UserEntity pendingUser(LocalDateTime expiry) {
    return UserEntity.builder()
        .username("bob")
        .email("bob@example.com")
        .name("Bob")
        .status(UserStatus.PENDING)
        .verificationTokenHash(TOKEN_HASH)
        .expiredVerificationTokenDate(expiry)
        .build();
  }
}
