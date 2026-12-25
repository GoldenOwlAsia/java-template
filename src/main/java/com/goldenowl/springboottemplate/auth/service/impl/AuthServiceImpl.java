package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.exception.BlacklistedTokenException;
import com.goldenowl.springboottemplate.app.exception.InvalidTokenException;
import com.goldenowl.springboottemplate.app.exception.LoginNotValidException;
import com.goldenowl.springboottemplate.app.exception.ResourceAlreadyExistsException;
import com.goldenowl.springboottemplate.app.exception.SignUpNotValidException;
import com.goldenowl.springboottemplate.app.utils.NormalizeUtils;
import com.goldenowl.springboottemplate.auth.dto.LoginRequestDTO;
import com.goldenowl.springboottemplate.auth.dto.LoginResponseDTO;
import com.goldenowl.springboottemplate.auth.dto.RegistrationDTO;
import com.goldenowl.springboottemplate.auth.dto.TokenResponseDTO;
import com.goldenowl.springboottemplate.auth.mapper.AuthMapper;
import com.goldenowl.springboottemplate.auth.properties.JwtProperties;
import com.goldenowl.springboottemplate.auth.service.AuthRateLimiter;
import com.goldenowl.springboottemplate.auth.service.AuthService;
import com.goldenowl.springboottemplate.auth.service.JwtService;
import com.goldenowl.springboottemplate.auth.service.JwtService.Session;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.auth.service.OAuth2LoginCodeService;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import com.goldenowl.springboottemplate.auth.utils.SecureTokenUtils;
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
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Slf4j
class AuthServiceImpl implements AuthService {

  private static final Duration VERIFICATION_TOKEN_TTL = Duration.ofHours(24);

  /** Any BCrypt hash with the encoder's cost (10); compared against when the user is unknown. */
  private static final String DUMMY_PASSWORD_HASH =
      "$2a$10$l/.ntO5ngnwgnStHoW/tx.W8b5gMuON7Z54PKAWvS0UpjbUJ9AGqW";

  private final AuthMapper authMapper;

  private final UserRepository userRepository;

  private final UserService userService;

  private final RoleService roleService;

  private final PasswordEncoder passwordEncoder;

  private final JwtProperties jwtProperties;

  private final JwtService jwtService;

  private final TokenBlacklistService tokenBlacklistService;

  private final AuthRateLimiter authRateLimiter;

  private final OAuth2LoginCodeService oauth2LoginCodeService;

  private final ApplicationEventPublisher eventPublisher;

  private final Clock clock;

  @Override
  public LoginResponseDTO login(LoginRequestDTO loginRequestDTO, String clientIp) {
    String username = loginRequestDTO.username();
    log.debug("Login attempt for username: {}", username);
    authRateLimiter.acquireLogin(username, clientIp);

    Optional<UserEntity> user = userService.findActiveUser(username);

    // Always run one bcrypt check so response time does not reveal whether the username exists.
    String passwordHash =
        user.map(UserEntity::getPassword).filter(hash -> hash != null).orElse(DUMMY_PASSWORD_HASH);
    boolean passwordMatches = passwordEncoder.matches(loginRequestDTO.password(), passwordHash);

    if (user.isEmpty() || user.get().getPassword() == null || !passwordMatches) {
      // Already counted by acquireLogin; only a success gives the attempt back.
      log.warn("Invalid login attempt for user: {}", username);
      throw new LoginNotValidException("Invalid username or password");
    }

    authRateLimiter.recordLoginSuccess(username, clientIp);
    log.info("User {} logged in successfully", username);
    return loginResponse(user.get());
  }

  @Override
  public void logout(String accessToken, String refreshToken) {
    TokenClaims refresh = requireRefreshToken(refreshToken);
    // An expired access token may still log out; a live one must belong to the same user.
    Optional<TokenClaims> access = jwtService.parse(accessToken).filter(TokenClaims::isAccessToken);
    if (access.isPresent() && !access.get().subject().equals(refresh.subject())) {
      throw new InvalidTokenException("Access and refresh tokens belong to different users");
    }
    access.ifPresent(tokenBlacklistService::blacklist);
    // Ends the whole session: every refresh and access token rotated from this login.
    tokenBlacklistService.revokeFamily(refresh.family(), jwtProperties.getRefreshTokenExp());
  }

  @Override
  public TokenResponseDTO refreshToken(String refreshToken) {
    TokenClaims refresh = requireRefreshToken(refreshToken);
    // Tokens from before sessions existed: their jti is the family and the session starts now.
    Session session =
        new Session(
            refresh.family(), refresh.authTime() != null ? refresh.authTime() : clock.instant());
    Duration sessionLeft = sessionTimeLeft(session);
    if (!sessionLeft.isPositive()) {
      throw new InvalidTokenException("Session expired, log in again");
    }
    if (tokenBlacklistService.isFamilyRevoked(session.familyId())) {
      throw new BlacklistedTokenException("Session has been revoked");
    }
    if (!tokenBlacklistService.tryConsumeRefreshToken(refresh)) {
      // A rotated-out token came back, so someone holds a copy. We cannot tell thief from owner:
      // end the session for both. The client has to log in again.
      tokenBlacklistService.revokeFamily(session.familyId(), jwtProperties.getRefreshTokenExp());
      log.warn("Refresh token reuse for {}; session {} revoked", refresh.subject(), session);
      throw new BlacklistedTokenException("Refresh token reuse detected, session revoked");
    }

    UserEntity user =
        userService
            .findActiveUser(refresh.subject())
            .orElseThrow(() -> new BlacklistedTokenException("User is no longer active"));
    return new TokenResponseDTO(
        jwtService.generateToken(user, session, min(jwtProperties.getTokenExp(), sessionLeft)),
        jwtService.generateRefreshToken(
            user, session, min(jwtProperties.getRefreshTokenExp(), sessionLeft)));
  }

  @Override
  public LoginResponseDTO exchangeOAuth2Code(String code) {
    String username =
        oauth2LoginCodeService
            .consume(code)
            .orElseThrow(() -> new InvalidTokenException("Invalid or expired login code"));
    return loginResponse(userService.getUserByUsername(username));
  }

  @Override
  @Transactional
  public void signup(RegistrationDTO registrationDTO, String clientIp) {
    log.info("Signing up user: {}", registrationDTO.username());
    authRateLimiter.acquireSignup(clientIp);
    String email = NormalizeUtils.lowerTrim(registrationDTO.email());
    checkExistingUser(registrationDTO.username(), email);

    UserEntity user = authMapper.mapToEntity(registrationDTO, new UserEntity());
    user.setEmail(email);
    user.setStatus(UserStatus.PENDING);
    user.setPassword(passwordEncoder.encode(registrationDTO.password()));
    String token = assignNewVerifyToken(user);
    userRepository.save(user);

    // Mail events go out after commit (UserMailDispatcher); a rollback sends nothing.
    eventPublisher.publishEvent(VerificationMailEvent.of(user, token));
    log.info("User {} signed up successfully with status PENDING", registrationDTO.username());
  }

  @Override
  @Transactional
  public void verifyUserRegistration(String token) {
    log.info("Verifying user registration");
    UserEntity user =
        userRepository
            .findByVerificationTokenHashAndStatus(
                SecureTokenUtils.sha256Hex(token), UserStatus.PENDING)
            .orElseThrow(() -> new SignUpNotValidException("Token is not valid"));

    if (user.getExpiredVerificationTokenDate() == null) {
      throw new SignUpNotValidException("Token is not valid");
    }
    if (now().isAfter(user.getExpiredVerificationTokenDate())) {
      throw new SignUpNotValidException("Token is expired");
    }

    user.setStatus(UserStatus.ACTIVE);
    // Clear and refill: Hibernate tracks the managed collection instance.
    user.getRoles().clear();
    user.getRoles().add(roleService.getRole(RoleName.USER));
    user.setVerificationTokenHash(null);
    user.setExpiredVerificationTokenDate(null);
    userRepository.save(user);

    eventPublisher.publishEvent(WelcomeMailEvent.of(user));
    log.info("User '{}' verified and activated successfully", user.getUsername());
  }

  @Override
  @Transactional
  public void refreshUserVerification(String username, String clientIp) {
    log.info("Refreshing verification token for username: {}", username);
    authRateLimiter.acquireVerificationResend(username, clientIp);
    userRepository
        .findByUsernameAndStatus(username, UserStatus.PENDING)
        .ifPresent(
            user -> {
              // Always a new token: only its hash is stored, so the old one cannot be mailed
              // again. The previous link stops working; the rate limit above caps resends.
              String token = assignNewVerifyToken(user);
              userRepository.save(user);
              eventPublisher.publishEvent(VerificationMailEvent.of(user, token));
            });
  }

  /** A fresh login: new session, so its tokens can be revoked apart from other devices. */
  private LoginResponseDTO loginResponse(UserEntity user) {
    Session session = Session.start(clock.instant());
    return authMapper.mapToLoginResponseDTO(
        user,
        jwtService.generateToken(user, session, jwtProperties.getTokenExp()),
        jwtService.generateRefreshToken(user, session, jwtProperties.getRefreshTokenExp()));
  }

  private Duration sessionTimeLeft(Session session) {
    Instant end = session.authTime().plus(jwtProperties.getSessionMaxAge());
    return Duration.between(clock.instant(), end);
  }

  private static Duration min(Duration a, Duration b) {
    return a.compareTo(b) <= 0 ? a : b;
  }

  private TokenClaims requireRefreshToken(String refreshToken) {
    return jwtService
        .parse(refreshToken)
        .filter(TokenClaims::isRefreshToken)
        .orElseThrow(() -> new InvalidTokenException("Invalid or expired refresh token"));
  }

  private void checkExistingUser(String username, String email) {
    if (userRepository.existsByUsername(username)) {
      throw new ResourceAlreadyExistsException("User", "username", username);
    }
    if (userRepository.existsByEmailIgnoreCase(email)) {
      throw new ResourceAlreadyExistsException("User", "email", email);
    }
  }

  /** Stores the hash on the user and returns the raw token, which only goes into the mail. */
  private String assignNewVerifyToken(UserEntity user) {
    String token = SecureTokenUtils.newToken();
    user.setVerificationTokenHash(SecureTokenUtils.sha256Hex(token));
    user.setExpiredVerificationTokenDate(now().plus(VERIFICATION_TOKEN_TTL));
    log.debug("Assigned new verification token for user {}", user.getUsername());
    return token;
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }
}
