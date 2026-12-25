package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.auth.properties.OAuth2Properties;
import com.goldenowl.springboottemplate.auth.utils.SecureTokenUtils;
import io.lettuce.core.RedisConnectionException;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class RedisOAuth2LoginCodeServiceTest {

  @Mock private StringRedisTemplate stringRedisTemplate;

  @Mock private ValueOperations<String, String> valueOperations;

  private RedisOAuth2LoginCodeService codeService;

  @BeforeEach
  void setUp() {
    OAuth2Properties properties = new OAuth2Properties();
    properties.setLoginCodeExp(Duration.ofSeconds(60));
    codeService = new RedisOAuth2LoginCodeService(stringRedisTemplate, properties);
  }

  @Test
  void issue_storesOnlyTheHashWithTtl() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

    String code = codeService.issue("alice");

    ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
    verify(valueOperations).set(key.capture(), eq("alice"), eq(Duration.ofSeconds(60)));
    assertEquals("auth:oauth2:code:" + SecureTokenUtils.sha256Hex(code), key.getValue());
    // 32 random bytes, base64url without padding.
    assertEquals(43, code.length());
  }

  @Test
  void consume_usesGetAndDelete() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.getAndDelete("auth:oauth2:code:" + SecureTokenUtils.sha256Hex("abc")))
        .thenReturn("alice");

    assertEquals(Optional.of("alice"), codeService.consume("abc"));
  }

  @Test
  void consume_rejectsBlankCodeWithoutRedis() {
    assertTrue(codeService.consume(" ").isEmpty());
    verifyNoInteractions(stringRedisTemplate);
  }

  @Test
  void consume_rejectsWhenRedisDown() {
    when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
    when(valueOperations.getAndDelete(anyString())).thenThrow(new RedisConnectionException("down"));

    assertTrue(codeService.consume("abc").isEmpty());
  }
}
