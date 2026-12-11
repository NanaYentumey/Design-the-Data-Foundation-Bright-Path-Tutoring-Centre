package com.amalitech.brightpath.error;

/**
 * Thrown when a session already holds as many students as its capacity allows. A one-to-one
 * session has a capacity of one, so adding a second student is refused here.
 */
public final class SessionFullException extends RuleViolationException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the booking that was refused and the database's explanation
   * @param cause the database's capacity-rule error
   */
  public SessionFullException(String message, Throwable cause) {
    super(message, cause);
  }
}
