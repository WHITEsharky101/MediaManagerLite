package ru.whitesharky.mediamanagerlite.adapter.api;

public class ApiException extends RuntimeException {
  public ApiException(String message, Throwable cause) {
    super(message + ": ", cause);
  }
}
