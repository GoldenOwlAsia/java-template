package com.goldenowl.springboottemplate.user.event;

import com.goldenowl.springboottemplate.email.dto.VerifyUserMailDTO;
import com.goldenowl.springboottemplate.user.entity.UserEntity;

/** Published inside the transaction; the mail goes out only after commit. */
public record VerificationMailEvent(VerifyUserMailDTO mail) {

  /** Snapshots the fields now, while the entity is still managed. */
  public static VerificationMailEvent of(UserEntity user) {
    return new VerificationMailEvent(
        VerifyUserMailDTO.builder()
            .email(user.getEmail())
            .name(user.getName())
            .verifyToken(user.getCurrentVerificationToken())
            .expiredDate(user.getExpiredVerificationTokenDate())
            .build());
  }
}
