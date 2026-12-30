package com.goldenowl.springboottemplate.user.listener;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.email.dto.VerifyUserMailDTO;
import com.goldenowl.springboottemplate.email.service.MailService;
import com.goldenowl.springboottemplate.user.event.VerificationMailEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

/** Mail events published inside a transaction reach SMTP only after it commits. */
@SpringBootTest
@ActiveProfiles(ProfileConstant.TEST)
class UserMailAfterCommitTest {

  private static final VerificationMailEvent EVENT =
      new VerificationMailEvent(
          VerifyUserMailDTO.builder().email("bob@example.com").verifyToken("token").build());

  @Autowired private ApplicationEventPublisher eventPublisher;

  @Autowired private TransactionTemplate transactionTemplate;

  @MockitoBean private MailService mailService;

  @Test
  void verificationMail_isSentAfterCommit() {
    transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(EVENT));

    verify(mailService, timeout(2000)).sendVerifyUserMail(any());
  }

  @Test
  void verificationMail_isNotSentWhenTransactionRollsBack() {
    transactionTemplate.executeWithoutResult(
        status -> {
          eventPublisher.publishEvent(EVENT);
          status.setRollbackOnly();
        });

    verify(mailService, after(500).never()).sendVerifyUserMail(any());
  }
}
