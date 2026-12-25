package com.goldenowl.springboottemplate.user.entity;

import com.goldenowl.springboottemplate.app.entity.BaseEntity;
import com.goldenowl.springboottemplate.user.enumeration.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.SoftDelete;

@Entity
@Table(name = "GO_USER")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SoftDelete
public class UserEntity extends BaseEntity {

  @Column(nullable = false)
  private String username;

  @Column private String password;

  @Column(nullable = false)
  private String email;

  @Column(nullable = false)
  private String name;

  @Column private String oauthId;

  @Column(nullable = false)
  @Enumerated(EnumType.STRING)
  @Builder.Default
  private UserStatus status = UserStatus.ACTIVE;

  /** SHA-256 of the mailed verification token; the token itself is never stored. */
  @Column private String verificationTokenHash;

  @Column private LocalDateTime expiredVerificationTokenDate;

  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
      name = "GO_USER_ROLES",
      joinColumns = @JoinColumn(name = "user_id"),
      inverseJoinColumns = @JoinColumn(name = "role_id"))
  @Builder.Default
  private Set<RoleEntity> roles = new HashSet<>();
}
