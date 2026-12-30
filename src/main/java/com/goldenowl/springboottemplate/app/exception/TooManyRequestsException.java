package com.goldenowl.springboottemplate.app.exception;

import java.time.Duration;
import lombok.Getter;

@Getter
public class TooManyRequestsException extends RuntimeException {

  /** Sent to clients as the {@code Retry-After} header. */
  private final Duration retryAfter;

  public TooManyRequestsException(String message, Duration retryAfter) {
    super(message);
    this.retryAfter = retryAfter;
  }
}
