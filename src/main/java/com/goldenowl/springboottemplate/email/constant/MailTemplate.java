package com.goldenowl.springboottemplate.email.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** One entry per mail: subject + Thymeleaf template under templates/email/. */
@Getter
@RequiredArgsConstructor
public enum MailTemplate {
  VERIFY_USER("Verify your account", "verify-user-mail-template.html"),
  WELCOME("Your account is ready", "welcome-mail-template.html");

  private final String subject;

  private final String templateName;
}
