package com.goldenowl.springboottemplate.auth.service;

import com.goldenowl.springboottemplate.user.entity.UserEntity;
import java.util.Collection;
import java.util.Map;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

public class CustomOAuth2User implements OAuth2User {

  private final UserEntity user;

  private final Collection<? extends GrantedAuthority> authorities;

  public CustomOAuth2User(UserEntity user, Collection<? extends GrantedAuthority> authorities) {
    this.user = user;
    this.authorities = authorities;
  }

  @Override
  public Map<String, Object> getAttributes() {
    return Map.of("user", user);
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return authorities;
  }

  @Override
  public String getName() {
    return user.getUsername();
  }
}
