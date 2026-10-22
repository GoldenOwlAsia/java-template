package com.goldenowl.springboottemplate.user.listener;

import com.goldenowl.springboottemplate.email.service.MailService;
import com.goldenowl.springboottemplate.user.event.VerificationMailEvent;
import com.goldenowl.springboottemplate.user.event.WelcomeMailEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
class UserMailDispatcher {

  private final MailService mailService;

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onVerificationMail(VerificationMailEvent event) {
    log.info("Preparing to send verification email for user: {}", event.mail().getEmail());
    try {
      mailService.sendVerifyUserMail(event.mail());
    } catch (Exception ex) {
      log.warn(
          "Failed to send verification email to {}: {}", event.mail().getEmail(), ex.getMessage());
    }
  }

  @Async
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
  public void onWelcomeMail(WelcomeMailEvent event) {
    try {
      mailService.sendCompleteUserMail(event.mail());
    } catch (Exception ex) {
      log.warn("Failed to send welcome email to {}: {}", event.mail().getEmail(), ex.getMessage());
    }
  }
}
