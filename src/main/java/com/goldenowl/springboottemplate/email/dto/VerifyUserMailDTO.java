package com.goldenowl.springboottemplate.email.dto;

import java.time.LocalDateTime;
import lombok.Builder;

@Builder
public record VerifyUserMailDTO(
    String email, String name, LocalDateTime expiredDate, String verifyToken) {}
