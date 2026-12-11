package com.amalitech.brightpath.error;

/**
 * Thrown when a booking overlaps a session the tutor already has. Choose another time or another
 * tutor, or cancel the clashing session first.
 */
public final class TutorDoubleBookedException extends RuleViolationException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the booking that was refused and the database's explanation
   * @param cause the database's exclusion-constraint error
   */
  public TutorDoubleBookedException(String message, Throwable cause) {
    super(message, cause);
  }
}
