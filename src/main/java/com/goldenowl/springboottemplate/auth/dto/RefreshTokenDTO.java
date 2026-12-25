package com.goldenowl.springboottemplate.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenDTO(
    @NotBlank(message = "Refresh token must not be blank")
        @Size(max = 4096, message = "Refresh token must be at most 4096 characters")
        String refreshToken) {}
