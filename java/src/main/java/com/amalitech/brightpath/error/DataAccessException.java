package com.amalitech.brightpath.error;

/**
 * Thrown when the database fails for a reason that is not a business rule, such as a lost
 * connection or an unexpected error. Trying again later may succeed. The message says what was
 * being attempted; the cause is the original database error.
 */
public final class DataAccessException extends BrightPathException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message what was being attempted and why it failed
   * @param cause the original database error
   */
  public DataAccessException(String message, Throwable cause) {
    super(message, cause);
  }
}
