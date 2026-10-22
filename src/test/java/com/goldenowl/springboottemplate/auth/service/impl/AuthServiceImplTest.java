package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.goldenowl.springboottemplate.app.exception.ResourceNotFoundException;
import com.goldenowl.springboottemplate.app.exception.SignUpNotValidException;
import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import com.goldenowl.springboottemplate.auth.dto.LoginRequestDTO;
import com.goldenowl.springboottemplate.auth.dto.LoginResponseDTO;
import com.goldenowl.springboottemplate.auth.dto.RegistrationDTO;
import com.goldenowl.springboottemplate.auth.dto.TokenResponseDTO;
import com.goldenowl.springboottemplate.auth.entity.RoleEntity;
import com.goldenowl.springboottemplate.auth.mapper.AuthMapper;
import com.goldenowl.springboottemplate.auth.properties.JwtProperties;
import com.goldenowl.springboottemplate.auth.service.AuthRateLimiter;
import com.goldenowl.springboottemplate.auth.service.JwtService;
import com.goldenowl.springboottemplate.auth.service.RoleService;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.goldenowl.springboottemplate.user.event.WelcomeMailEvent;
import com.goldenowl.springboottemplate.user.repository.UserRepository;
import com.goldenowl.springboottemplate.user.service.UserService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

  private static final String IP = "203.0.113.7";

  @Mock private AuthMapper authMapper;

  @Mock private UserRepository userRepository;

  @Mock private UserService userService;

  @Mock private RoleService roleService;

  @Mock private PasswordEncoder passwordEncoder;

  @Mock private JwtProperties jwtProperties;

  @Mock private JwtService jwtService;

  @Mock private TokenBlacklistService tokenBlacklistService;

  @Mock private AuthRateLimiter authRateLimiter;

  @Mock private ApplicationEventPublisher eventPublisher;

  @InjectMocks private AuthServiceImpl authService;

  private UserEntity activeUser;

  @BeforeEach
  void setUp() {
    activeUser =
        UserEntity.builder()
            .username("admin")
            .password("encoded")
            .email("admin@example.com")
            .name("Admin")
            .status(UserStatus.ACTIVE)
            .roles(new HashSet<>())
            .build();
  }

  @Test
  void login_returnsTokensForActiveUser() {
    LoginResponseDTO mapped = new LoginResponseDTO();
    mapped.setUsername("admin");

    when(userService.getUserByUsername("admin")).thenReturn(activeUser);
    when(passwordEncoder.matches("secret", "encoded")).thenReturn(true);
    when(authMapper.mapToLoginResponseDTO(activeUser)).thenReturn(mapped);
    when(jwtProperties.getTokenExp()).thenReturn(Duration.ofMinutes(15));
    when(jwtProperties.getRefreshTokenExp()).thenReturn(Duration.ofDays(7));
    when(jwtService.generateToken(activeUser, Duration.ofMinutes(15))).thenReturn("access");
    when(jwtService.generateRefreshToken(activeUser, Duration.ofDays(7))).thenReturn("refresh");

    LoginResponseDTO response = authService.login(loginRequest("admin", "secret"), IP);

    assertEquals("admin", response.getUsername());
    assertEquals("access", response.getToken());
    assertEquals("refresh", response.getRefreshToken());
  }

  @Test
  void login_resetsAttemptCounterOnSuccess() {
    when(userService.getUserByUsername(anyString())).thenReturn(activeUser);
    when(passwordEncoder.matches("secret", "encoded")).thenReturn(true);
    when(authMapper.mapToLoginResponseDTO(activeUser)).thenReturn(new LoginResponseDTO());

    authService.login(loginRequest("Admin", "secret"), IP);

    verify(authRateLimiter).recordLoginSuccess("Admin", IP);
  }

  @Test
  void login_rejectsWhenTooManyAttempts() {
    doThrow(new TooManyRequestsException("slow down", Duration.ofMinutes(5)))
        .when(authRateLimiter)
        .checkLogin("admin", IP);

    assertThrows(
        TooManyRequestsException.class,
        () -> authService.login(loginRequest("admin", "secret"), IP));
    verifyNoInteractions(userService, passwordEncoder, jwtService);
  }

  @Test
  void login_rejectsUnknownUsername() {
    when(userService.getUserByUsername("missing"))
        .thenThrow(new ResourceNotFoundException("User not found"));

    assertThrows(
        LoginNotValidException.class,
        () -> authService.login(loginRequest("missing", "secret"), IP));
    verifyNoInteractions(passwordEncoder, jwtService);
    verify(authRateLimiter).recordLoginFailure("missing", IP);
  }

  @Test
  void login_rejectsInactiveUser() {
    activeUser.setStatus(UserStatus.PENDING);
    when(userService.getUserByUsername("admin")).thenReturn(activeUser);

    assertThrows(
        LoginNotValidException.class, () -> authService.login(loginRequest("admin", "secret"), IP));
  }

  @Test
  void login_rejectsNullPassword() {
    activeUser.setPassword(null);
    when(userService.getUserByUsername("admin")).thenReturn(activeUser);

    assertThrows(
        LoginNotValidException.class, () -> authService.login(loginRequest("admin", "secret"), IP));
  }

  @Test
  void login_rejectsWrongPassword() {
    when(userService.getUserByUsername("admin")).thenReturn(activeUser);
    when(passwordEncoder.matches("wrong", "encoded")).thenReturn(false);

    assertThrows(
        LoginNotValidException.class, () -> authService.login(loginRequest("admin", "wrong"), IP));
    verify(authRateLimiter).recordLoginFailure("admin", IP);
    verify(authRateLimiter, never()).recordLoginSuccess(anyString(), anyString());
  }

  @Test
  void logout_blacklistsAccessAndRefreshTokens() {
    when(jwtService.validateToken("refresh")).thenReturn(true);
    when(jwtService.isRefreshToken("refresh")).thenReturn(true);
    when(jwtService.validateToken("access")).thenReturn(true);
    when(jwtService.extractUsername("access")).thenReturn("admin");
    when(jwtService.extractUsername("refresh")).thenReturn("admin");

    authService.logout("access", "refresh");

    verify(tokenBlacklistService).blacklistAccessToken("access");
    verify(tokenBlacklistService).blacklistRefreshToken("refresh");
  }

  @Test
  void logout_allowsExpiredAccessToken() {
    when(jwtService.validateToken("refresh")).thenReturn(true);
    when(jwtService.isRefreshToken("refresh")).thenReturn(true);
    when(jwtService.validateToken("expired-access")).thenReturn(false);

    authService.logout("expired-access", "refresh");

    verify(tokenBlacklistService).blacklistRefreshToken("refresh");
  }

  @Test
  void logout_rejectsInvalidRefreshToken() {
    when(jwtService.validateToken("access")).thenReturn(true);
    when(jwtService.isRefreshToken("access")).thenReturn(false);

    assertThrows(InvalidTokenException.class, () -> authService.logout("access", "access"));
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void logout_rejectsTokensOfDifferentUsers() {
    when(jwtService.validateToken("refresh")).thenReturn(true);
    when(jwtService.isRefreshToken("refresh")).thenReturn(true);
    when(jwtService.validateToken("access")).thenReturn(true);
    when(jwtService.extractUsername("access")).thenReturn("alice");
    when(jwtService.extractUsername("refresh")).thenReturn("bob");

    assertThrows(InvalidTokenException.class, () -> authService.logout("access", "refresh"));
    verifyNoInteractions(tokenBlacklistService);
  }

  @Test
  void refreshToken_rejectsInvalidToken() {
    when(jwtService.validateToken("bad")).thenReturn(false);

    assertThrows(InvalidTokenException.class, () -> authService.refreshToken("bad"));
    verify(tokenBlacklistService, never()).tryConsumeRefreshToken(any());
  }

  @Test
  void refreshToken_rejectsNonRefreshToken() {
    when(jwtService.validateToken("access")).thenReturn(true);
    when(jwtService.isRefreshToken("access")).thenReturn(false);

    assertThrows(InvalidTokenException.class, () -> authService.refreshToken("access"));
  }

  @Test
  void refreshToken_rejectsAlreadyUsedOrBlacklistedToken() {
    when(jwtService.validateToken("refresh")).thenReturn(true);
    when(jwtService.isRefreshToken("refresh")).thenReturn(true);
    when(tokenBlacklistService.tryConsumeRefreshToken("refresh")).thenReturn(false);

    assertThrows(BlacklistedTokenException.class, () -> authService.refreshToken("refresh"));
  }

  @Test
  void refreshToken_rotatesTokensAndConsumesOldRefresh() {
    when(jwtService.validateToken("refresh")).thenReturn(true);
    when(jwtService.isRefreshToken("refresh")).thenReturn(true);
    when(tokenBlacklistService.tryConsumeRefreshToken("refresh")).thenReturn(true);
    when(jwtService.extractUsername("refresh")).thenReturn("admin");
    when(userService.getUserByUsername("admin")).thenReturn(activeUser);
    when(jwtProperties.getTokenExp()).thenReturn(Duration.ofMinutes(15));
    when(jwtProperties.getRefreshTokenExp()).thenReturn(Duration.ofDays(7));
    when(jwtService.generateToken(activeUser, Duration.ofMinutes(15))).thenReturn("new-access");
    when(jwtService.generateRefreshToken(activeUser, Duration.ofDays(7))).thenReturn("new-refresh");

    TokenResponseDTO response = authService.refreshToken("refresh");

    assertEquals("new-access", response.getAccessToken());
    assertEquals("new-refresh", response.getRefreshToken());
    verify(tokenBlacklistService).tryConsumeRefreshToken("refresh");
    verify(tokenBlacklistService, never()).blacklistRefreshToken(any());
  }

  @Test
  void getLoginResponseWithAssignedTokens_mapsUserAndSetsTokens() {
    LoginResponseDTO mapped = new LoginResponseDTO();
    mapped.setUsername("admin");
    when(userService.getUserByUsername("admin")).thenReturn(activeUser);
    when(authMapper.mapToLoginResponseDTO(activeUser)).thenReturn(mapped);
    when(jwtProperties.getTokenExp()).thenReturn(Duration.ofMinutes(15));
    when(jwtProperties.getRefreshTokenExp()).thenReturn(Duration.ofDays(7));
    when(jwtService.generateToken(activeUser, Duration.ofMinutes(15))).thenReturn("access");
    when(jwtService.generateRefreshToken(activeUser, Duration.ofDays(7))).thenReturn("refresh");

    LoginResponseDTO response = authService.getLoginResponseWithAssignedTokens("admin");

    assertEquals("access", response.getToken());
    assertEquals("refresh", response.getRefreshToken());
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
  void signup_persistsPendingUserWithEncodedPasswordAndVerifyToken() {
    RegistrationDTO dto = registration("bob", "bob@example.com");
    UserEntity mapped = new UserEntity();
    when(userRepository.existsByUsername("bob")).thenReturn(false);
    when(userRepository.existsByEmailIgnoreCase("bob@example.com")).thenReturn(false);
    when(authMapper.mapToEntity(eq(dto), any(UserEntity.class))).thenReturn(mapped);
    when(passwordEncoder.encode("Password1")).thenReturn("encoded-pass");

    authService.signup(dto, IP);

    ArgumentCaptor<UserEntity> captor = ArgumentCaptor.forClass(UserEntity.class);
    verify(userRepository).save(captor.capture());
    UserEntity saved = captor.getValue();
    assertEquals(UserStatus.PENDING, saved.getStatus());
    assertEquals("encoded-pass", saved.getPassword());
    assertEquals("bob@example.com", saved.getEmail());
    assertNotNull(saved.getCurrentVerificationToken());
    assertNotNull(saved.getExpiredVerificationTokenDate());
  }

  @Test
  void signup_normalizesEmailBeforeDuplicateCheck() {
    RegistrationDTO dto = registration("bob", " Bob@Example.COM ");
    when(userRepository.existsByUsername("bob")).thenReturn(false);
    when(userRepository.existsByEmailIgnoreCase("bob@example.com")).thenReturn(true);

    assertThrows(ResourceAlreadyExistsException.class, () -> authService.signup(dto, IP));
    verify(userRepository).existsByEmailIgnoreCase("bob@example.com");
  }

  @Test
  void verifyUserRegistration_rejectsUnknownToken() {
    when(userRepository.findByCurrentVerificationTokenAndStatus("token", UserStatus.PENDING))
        .thenReturn(Optional.empty());

    assertThrows(SignUpNotValidException.class, () -> authService.verifyUserRegistration("token"));
  }

  @Test
  void verifyUserRegistration_rejectsNullExpiry() {
    UserEntity pending = pendingUser(null);
    when(userRepository.findByCurrentVerificationTokenAndStatus("token", UserStatus.PENDING))
        .thenReturn(Optional.of(pending));

    assertThrows(SignUpNotValidException.class, () -> authService.verifyUserRegistration("token"));
  }

  @Test
  void verifyUserRegistration_rejectsExpiredToken() {
    UserEntity pending = pendingUser(LocalDateTime.now().minusMinutes(1));
    when(userRepository.findByCurrentVerificationTokenAndStatus("token", UserStatus.PENDING))
        .thenReturn(Optional.of(pending));

    assertThrows(SignUpNotValidException.class, () -> authService.verifyUserRegistration("token"));
  }

  @Test
  void verifyUserRegistration_activatesUserAndSendsWelcomeMail() {
    UserEntity pending = pendingUser(LocalDateTime.now().plusMinutes(10));
    pending.setRoles(new HashSet<>());
    RoleEntity userRole = new RoleEntity();
    userRole.setName("USER");

    when(userRepository.findByCurrentVerificationTokenAndStatus("token", UserStatus.PENDING))
        .thenReturn(Optional.of(pending));
    when(roleService.getRoleByName("USER")).thenReturn(userRole);

    authService.verifyUserRegistration("token");

    assertEquals(UserStatus.ACTIVE, pending.getStatus());
    assertNull(pending.getCurrentVerificationToken());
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
    when(userRepository.findByUsernameAndStatusIn("ghost", List.of(UserStatus.PENDING)))
        .thenReturn(Optional.empty());

    authService.refreshUserVerification("ghost", IP);

    verify(userRepository, never()).save(any());
  }

  @Test
  void refreshUserVerification_skipsWhenTokenStillValid() {
    UserEntity pending = pendingUser(LocalDateTime.now().plusMinutes(5));
    pending.setCurrentVerificationToken("existing");
    when(userRepository.findByUsernameAndStatusIn("bob", List.of(UserStatus.PENDING)))
        .thenReturn(Optional.of(pending));

    authService.refreshUserVerification("bob", IP);

    verify(userRepository, never()).save(any());
    assertEquals("existing", pending.getCurrentVerificationToken());
  }

  @Test
  void refreshUserVerification_issuesNewTokenWhenExpired() {
    UserEntity pending = pendingUser(LocalDateTime.now().minusMinutes(1));
    pending.setCurrentVerificationToken("old");
    when(userRepository.findByUsernameAndStatusIn("bob", List.of(UserStatus.PENDING)))
        .thenReturn(Optional.of(pending));

    authService.refreshUserVerification("bob", IP);

    verify(userRepository).save(pending);
    assertNotNull(pending.getCurrentVerificationToken());
    assertTrue(pending.getExpiredVerificationTokenDate().isAfter(LocalDateTime.now()));
  }

  private static LoginRequestDTO loginRequest(String username, String password) {
    LoginRequestDTO dto = new LoginRequestDTO();
    dto.setUsername(username);
    dto.setPassword(password);
    return dto;
  }

  private static RegistrationDTO registration(String username, String email) {
    RegistrationDTO dto = new RegistrationDTO();
    dto.setUsername(username);
    dto.setPassword("Password1");
    dto.setName("Bob");
    dto.setEmail(email);
    return dto;
  }

  private static UserEntity pendingUser(LocalDateTime expiry) {
    return UserEntity.builder()
        .username("bob")
        .email("bob@example.com")
        .name("Bob")
        .status(UserStatus.PENDING)
        .currentVerificationToken("token")
        .expiredVerificationTokenDate(expiry)
        .roles(Set.of())
        .build();
  }
}
