package com.amalitech.brightpath.error;

/**
 * Thrown when a student is booked into a session with no hourly rate in force on its date.
 * Record the student's rate first; otherwise the lesson could not be billed.
 */
public final class MissingRateException extends RuleViolationException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the booking that was refused and the database's explanation
   * @param cause the database's error
   */
  public MissingRateException(String message, Throwable cause) {
    super(message, cause);
  }
}
