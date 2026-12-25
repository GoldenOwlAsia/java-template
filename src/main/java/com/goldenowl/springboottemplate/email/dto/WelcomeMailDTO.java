package com.goldenowl.springboottemplate.email.dto;

import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record WelcomeMailDTO(String email, String name, String username, LocalDateTime createdAt) {}
