package com.goldenowl.springboottemplate.user.listener;

import com.goldenowl.springboottemplate.user.entity.UserEntity;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import com.goldenowl.springboottemplate.user.event.VerificationMailEvent;
import com.goldenowl.springboottemplate.user.event.WelcomeMailEvent;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostUpdate;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Publishes mail events from JPA callbacks. {@link UserMailDispatcher} sends them after commit, so
 * a rolled-back save sends nothing.
 */
@Component
@RequiredArgsConstructor
public class UserEntityListener {

  private final ApplicationEventPublisher eventPublisher;

  @PostPersist
  public void onPersist(UserEntity user) {
    if (user.getStatus() == UserStatus.PENDING) {
      eventPublisher.publishEvent(VerificationMailEvent.of(user));
      return;
    }
    if (user.getStatus() == UserStatus.ACTIVE) {
      eventPublisher.publishEvent(WelcomeMailEvent.of(user));
    }
  }

  @PostUpdate
  public void onUpdate(UserEntity user) {
    if (user.getStatus() == UserStatus.PENDING) {
      eventPublisher.publishEvent(VerificationMailEvent.of(user));
    }
  }
}
