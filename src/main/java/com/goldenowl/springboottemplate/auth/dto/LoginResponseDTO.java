package com.goldenowl.springboottemplate.auth.dto;

import java.util.List;

public record LoginResponseDTO(
    String username,
    String email,
    String name,
    String oauthId,
    List<String> roles,
    String token,
    String refreshToken) {}
