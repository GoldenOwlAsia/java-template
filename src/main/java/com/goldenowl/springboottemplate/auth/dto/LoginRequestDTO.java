package com.goldenowl.springboottemplate.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginRequestDTO(
    // A username or, for Google accounts, an email. No whitespace or control characters: it is
    // logged, and a line break would let anyone forge log lines.
    @NotBlank(message = "Username must not be blank")
        @Size(max = 254, message = "Username must be at most 254 characters")
        @Pattern(regexp = "^[^\\s\\p{Cntrl}]*$", message = "Username is not valid")
        String username,
    @NotBlank(message = "Password must not be blank")
        @Size(max = 128, message = "Password must be at most 128 characters")
        String password) {}
