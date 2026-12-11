package com.amalitech.brightpath.error;

/**
 * Thrown when a session is not in a state that allows the change, for example rescheduling a
 * session that already took place. History is never rewritten, so only scheduled sessions can be
 * moved, completed, cancelled or removed.
 */
public final class InvalidSessionChangeException extends RuleViolationException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the change that was refused and why
   */
  public InvalidSessionChangeException(String message) {
    super(message, null);
  }
}
