package com.goldenowl.springboottemplate.auth.properties;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "goldenowl.jwt")
@Validated
@Data
public class JwtProperties {

  @NotNull private Duration tokenExp;

  @NotNull private Duration refreshTokenExp;

  /** Hard cap on one login: refreshing never extends a session past {@code auth_time} + this. */
  @NotNull private Duration sessionMaxAge = Duration.ofDays(30);

  /** Checked in JwtConfig (length, sample key). */
  private String secretKey;
}
