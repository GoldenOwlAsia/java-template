package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.service.OAuth2LoginCodeService;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile(ProfileConstant.TEST)
class InMemoryOAuth2LoginCodeService implements OAuth2LoginCodeService {

  private final Map<String, String> codes = new ConcurrentHashMap<>();

  @Override
  public String issue(String username) {
    String code = UUID.randomUUID().toString();
    codes.put(code, username);
    return code;
  }

  @Override
  public Optional<String> consume(String code) {
    return code == null ? Optional.empty() : Optional.ofNullable(codes.remove(code));
  }
}
