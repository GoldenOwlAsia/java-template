package com.goldenowl.springboottemplate.auth.service;

import com.goldenowl.springboottemplate.app.utils.NormalizeUtils;
import com.goldenowl.springboottemplate.user.entity.RoleEntity;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.RoleName;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.goldenowl.springboottemplate.user.event.WelcomeMailEvent;
import com.goldenowl.springboottemplate.user.repository.UserRepository;
import com.goldenowl.springboottemplate.user.service.RoleService;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Component
@RequiredArgsConstructor
@Slf4j
public class CustomOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

  private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate =
      new DefaultOAuth2UserService();

  private final UserRepository userRepository;

  private final RoleService roleService;

  private final PasswordEncoder passwordEncoder;

  private final ApplicationEventPublisher eventPublisher;

  @Override
  @Transactional
  public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
    OAuth2User oauth2User = delegate.loadUser(userRequest);
    String registrationId = userRequest.getClientRegistration().getRegistrationId();
    String email = requireVerifiedEmail(oauth2User, registrationId);
    String oauthId = registrationId + ":" + subjectOf(oauth2User);
    log.info("OAuth2 login request from provider: {} with email: {}", registrationId, email);

    UserEntity user =
        userRepository
            .findByEmailIgnoreCase(email)
            .orElseGet(() -> createOAuthUser(oauth2User, email, oauthId));

    boolean dirty = false;
    if (user.getStatus() == UserStatus.PENDING) {
      claimPendingAccount(user);
      dirty = true;
    }
    // Only PENDING is promoted; any other non-active status (e.g. a future BLOCKED) stays locked.
    if (user.getStatus() != UserStatus.ACTIVE) {
      log.warn("OAuth2 login rejected for {}: account status {}", email, user.getStatus());
      throw new OAuth2AuthenticationException(
          new OAuth2Error("account_disabled", "Account is not active", null));
    }
    if (!oauthId.equals(user.getOauthId())) {
      user.setOauthId(oauthId);
      dirty = true;
    }
    if (dirty) {
      userRepository.save(user);
    }

    return new CustomOAuth2User(user, oauth2User.getAuthorities());
  }

  private static String requireVerifiedEmail(OAuth2User oauth2User, String registrationId) {
    String email = oauth2User.getAttribute("email");
    Object verified = oauth2User.getAttribute("email_verified");
    boolean isVerified = Boolean.TRUE.equals(verified) || "true".equals(verified);
    if (!StringUtils.hasText(email) || !isVerified) {
      log.warn(
          "OAuth2 login rejected from provider {}: missing or unverified email", registrationId);
      throw new OAuth2AuthenticationException(
          new OAuth2Error("invalid_email", "A verified email is required", null));
    }
    return NormalizeUtils.lowerTrim(email);
  }

  private static String subjectOf(OAuth2User oauth2User) {
    String subject = oauth2User.getAttribute("sub");
    return subject != null ? subject : oauth2User.getName();
  }

  private UserEntity createOAuthUser(OAuth2User oauth2User, String email, String oauthId) {
    log.info("No existing user found with email: {}. Creating new user...", email);
    UserEntity user =
        userRepository.save(
            UserEntity.builder()
                .email(email)
                .username(email)
                .name(oauth2User.getAttribute("name"))
                .password(randomPassword())
                .status(UserStatus.ACTIVE)
                .roles(defaultRoles())
                .oauthId(oauthId)
                .build());
    eventPublisher.publishEvent(WelcomeMailEvent.of(user));
    return user;
  }

  /**
   * Whoever registered this pending account never proved they own the email. Drop their password
   * and verification token so only the provider login works.
   */
  private void claimPendingAccount(UserEntity user) {
    log.info("Claiming pending account for email {} via OAuth2", user.getEmail());
    user.setPassword(randomPassword());
    user.setVerificationTokenHash(null);
    user.setExpiredVerificationTokenDate(null);
    user.setStatus(UserStatus.ACTIVE);
    if (user.getRoles().isEmpty()) {
      user.setRoles(defaultRoles());
    }
  }

  private String randomPassword() {
    return passwordEncoder.encode(UUID.randomUUID().toString());
  }

  // Mutable: Hibernate may clear() and refill the collection later.
  private Set<RoleEntity> defaultRoles() {
    return new HashSet<>(Set.of(roleService.getRole(RoleName.USER)));
  }
}
