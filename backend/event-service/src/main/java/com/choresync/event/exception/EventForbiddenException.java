package com.choresync.event.exception;

public class EventForbiddenException extends RuntimeException {
  public EventForbiddenException(String message) {
    super(message);
  }
}
