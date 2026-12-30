package com.goldenowl.springboottemplate.user.dto;

import java.time.LocalDateTime;
import java.util.List;

public record UserProfileDTO(
    String id,
    String username,
    String email,
    String name,
    List<String> roles,
    LocalDateTime createdAt) {}
