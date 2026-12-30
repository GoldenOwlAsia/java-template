package com.goldenowl.springboottemplate.app.exception;

/** Client input that passed bean validation but is still not acceptable (400). */
public class InvalidRequestException extends RuntimeException {

  public InvalidRequestException(String message) {
    super(message);
  }
}
