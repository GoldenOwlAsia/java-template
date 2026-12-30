package com.goldenowl.springboottemplate.user.event;

import com.goldenowl.springboottemplate.email.dto.WelcomeMailDTO;
import com.goldenowl.springboottemplate.user.entity.UserEntity;

/** Published inside the transaction; the mail goes out only after commit. */
public record WelcomeMailEvent(WelcomeMailDTO mail) {

  /** Snapshots the fields now, while the entity is still managed. */
  public static WelcomeMailEvent of(UserEntity user) {
    return new WelcomeMailEvent(
        WelcomeMailDTO.builder()
            .email(user.getEmail())
            .name(user.getName())
            .username(user.getUsername())
            .createdAt(user.getCreatedAt())
            .build());
  }
}
