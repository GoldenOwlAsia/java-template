package com.goldenowl.springboottemplate.auth.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "goldenowl.oauth2")
@Validated
@Data
public class OAuth2Properties {

  /** Frontend page that receives {@code ?code=} (success) or {@code ?error=} (failure). */
  @NotBlank private String redirectUri;

  /** Lifetime of the one-time code the frontend exchanges for JWTs. */
  @NotNull private Duration loginCodeExp = Duration.ofSeconds(60);
}
