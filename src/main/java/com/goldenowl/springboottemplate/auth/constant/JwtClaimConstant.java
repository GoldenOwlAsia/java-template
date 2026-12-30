package com.goldenowl.springboottemplate.auth.constant;

import lombok.experimental.UtilityClass;

/** Claim names and values shared by the JWT signer and the resource-server decoder. */
@UtilityClass
public class JwtClaimConstant {

  public static final String TOKEN_TYPE = "token_type";

  public static final String ACCESS_TOKEN = "access";

  public static final String REFRESH_TOKEN = "refresh";

  public static final String ROLES = "roles";

  public static final String PERMISSIONS = "permissions";

  /** Session (refresh token family) id; shared by every token rotated from one login. */
  public static final String FAMILY_ID = "fid";

  /** OIDC {@code auth_time}: epoch seconds of the login that started the session. */
  public static final String AUTH_TIME = "auth_time";
}
