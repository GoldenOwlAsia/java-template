package com.goldenowl.springboottemplate.app.entity;

import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Base superclass for JPA entities with a primary key and optimistic locking field. */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public abstract class BaseEntity {

  /** Primary key. */
  @Id @UuidGenerator private String id;

  /** Optimistic locking field (named {@code ol} because {@code version} is often overloaded). */
  @Setter(AccessLevel.NONE)
  @Version
  private long ol;

  /** Timestamp when the database record was inserted. */
  @Setter(AccessLevel.NONE)
  @CreatedDate
  private LocalDateTime createdAt;

  /** Username who created the entity. */
  @Setter(AccessLevel.NONE)
  @CreatedBy
  private String createdBy;

  /** Timestamp when the database record was updated the last time. */
  @Setter(AccessLevel.NONE)
  @LastModifiedDate
  private LocalDateTime lastModifiedAt;

  /** Username who modified the entity. */
  @Setter(AccessLevel.NONE)
  @LastModifiedBy
  private String lastModifiedBy;
}
