package com.choresync.email.exception;

public class EmailForbiddenException extends RuntimeException {
  public EmailForbiddenException(String message) {
    super(message);
  }
}
