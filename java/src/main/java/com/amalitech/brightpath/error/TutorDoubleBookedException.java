package com.amalitech.brightpath.error;

/**
 * The booking was refused because the tutor already has a session that overlaps it. Choose
 * another time or another tutor, or cancel the clashing session first.
 */
public class TutorDoubleBookedException extends DataAccessException {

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
