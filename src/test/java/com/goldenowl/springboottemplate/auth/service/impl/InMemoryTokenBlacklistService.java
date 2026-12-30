package com.goldenowl.springboottemplate.auth.service.impl;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.auth.service.JwtService.TokenClaims;
import com.goldenowl.springboottemplate.auth.service.TokenBlacklistService;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile(ProfileConstant.TEST)
class InMemoryTokenBlacklistService implements TokenBlacklistService {

  private final Set<String> accessTokenIds = ConcurrentHashMap.newKeySet();

  private final Set<String> refreshTokenIds = ConcurrentHashMap.newKeySet();

  private final Set<String> familyIds = ConcurrentHashMap.newKeySet();

  @Override
  public void blacklist(TokenClaims token) {
    (token.isRefreshToken() ? refreshTokenIds : accessTokenIds).add(token.id());
  }

  @Override
  public boolean tryConsumeRefreshToken(TokenClaims refreshToken) {
    return refreshTokenIds.add(refreshToken.id());
  }

  @Override
  public void revokeFamily(String familyId, Duration ttl) {
    familyIds.add(familyId);
  }

  @Override
  public boolean isFamilyRevoked(String familyId) {
    return familyIds.contains(familyId);
  }

  @Override
  public boolean isAccessTokenBlacklisted(TokenClaims accessToken) {
    return accessTokenIds.contains(accessToken.id())
        || (accessToken.familyId() != null && familyIds.contains(accessToken.familyId()));
  }
}
