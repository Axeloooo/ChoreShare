package com.choresync.user.exception;

public class UserForbiddenException extends RuntimeException {
  public UserForbiddenException(String message) {
    super(message);
  }
}
