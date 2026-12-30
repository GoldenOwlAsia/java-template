package com.goldenowl.springboottemplate.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OAuth2CodeDTO(
    @NotBlank(message = "Code must not be blank")
        @Size(max = 128, message = "Code must be at most 128 characters")
        String code) {}
