package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import com.goldenowl.springboottemplate.auth.service.OAuth2LoginCodeService;
import com.goldenowl.springboottemplate.auth.utils.SecureTokenUtils;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Unlike the blacklist this cannot fail open: without Redis there is nowhere to keep the code, so
 * {@link #issue} throws and the success handler redirects with an error.
 */
@Service
@Profile("!" + ProfileConstant.TEST)
@RequiredArgsConstructor
@Slf4j
class RedisOAuth2LoginCodeService implements OAuth2LoginCodeService {

  private static final String KEY_PREFIX = "auth:oauth2:code:";

  private final StringRedisTemplate stringRedisTemplate;

  private final OAuth2Properties oauth2Properties;

  @Override
  public String issue(String username) {
    String code = SecureTokenUtils.newToken();
    stringRedisTemplate.opsForValue().set(key(code), username, oauth2Properties.getLoginCodeExp());
    return code;
  }

  @Override
  public Optional<String> consume(String code) {
    if (!StringUtils.hasText(code)) {
      return Optional.empty();
    }
    try {
      // GETDEL: atomic, so two concurrent exchanges cannot both succeed.
      return Optional.ofNullable(stringRedisTemplate.opsForValue().getAndDelete(key(code)));
    } catch (Exception ex) {
      log.warn("Redis unavailable; reject OAuth2 login code: {}", ex.getMessage());
      return Optional.empty();
    }
  }

  /** Hashed: reading Redis must not be enough to redeem a code. */
  private static String key(String code) {
    return KEY_PREFIX + SecureTokenUtils.sha256Hex(code);
  }
}
