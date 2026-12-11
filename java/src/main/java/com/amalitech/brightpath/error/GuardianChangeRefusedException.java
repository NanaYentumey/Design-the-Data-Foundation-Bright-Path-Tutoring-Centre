package com.amalitech.brightpath.error;

/**
 * Thrown when a student who already has bookings would move to another guardian. Their past
 * lessons are billed to the current guardian, so moving them would rewrite past statements.
 */
public final class GuardianChangeRefusedException extends RuleViolationException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the change that was refused and the database's explanation
   * @param cause the database's error
   */
  public GuardianChangeRefusedException(String message, Throwable cause) {
    super(message, cause);
  }
}
