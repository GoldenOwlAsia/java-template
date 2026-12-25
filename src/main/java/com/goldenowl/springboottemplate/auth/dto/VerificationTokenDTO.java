package com.goldenowl.springboottemplate.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** In the body, not the URL: URLs end up in proxy and access logs. */
public record VerificationTokenDTO(
    @NotBlank(message = "Token must not be blank")
        @Size(max = 128, message = "Token must be at most 128 characters")
        String token) {}
