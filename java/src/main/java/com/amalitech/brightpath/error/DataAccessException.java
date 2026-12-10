package com.amalitech.brightpath.error;

/**
 * Thrown when the database cannot do what was asked. The message says what was being attempted;
 * the cause, when there is one, is the original database error.
 */
public class DataAccessException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message what was being attempted and why it failed
   * @param cause the original error, or {@code null} if the failure was detected before the
   *     database was asked
   */
  public DataAccessException(String message, Throwable cause) {
    super(message, cause);
  }
}
