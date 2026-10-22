package com.goldenowl.springboottemplate.user.listener;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import com.goldenowl.springboottemplate.email.service.MailService;
import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.goldenowl.springboottemplate.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles(ProfileConstant.TEST)
class UserMailAfterCommitTest {

  @Autowired private UserRepository userRepository;

  @Autowired private TransactionTemplate transactionTemplate;

  @MockitoBean private MailService mailService;

  @Test
  void verificationMail_isSentAfterCommit() {
    transactionTemplate.executeWithoutResult(status -> userRepository.save(pendingUser()));

    verify(mailService, timeout(2000)).sendVerifyUserMail(any());
  }

  @Test
  void verificationMail_isNotSentWhenTransactionRollsBack() {
    transactionTemplate.executeWithoutResult(
        status -> {
          userRepository.saveAndFlush(pendingUser());
          status.setRollbackOnly();
        });

    verify(mailService, after(500).never()).sendVerifyUserMail(any());
  }

  private static UserEntity pendingUser() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return UserEntity.builder()
        .username("user" + suffix)
        .email(suffix + "@example.com")
        .name("Pending")
        .password("encoded")
        .status(UserStatus.PENDING)
        .currentVerificationToken(UUID.randomUUID().toString())
        .expiredVerificationTokenDate(LocalDateTime.now().plusHours(1))
        .build();
  }
}
