package com.amalitech.brightpath.error;

/**
 * Thrown when a business rule refuses a change, such as a double booking or editing a session that
 * already took place. Retrying the same request will be refused again; the subclass names the
 * rule and says what to change.
 */
public abstract class RuleViolationException extends BrightPathException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the change that was refused and why
   * @param cause the database's error when the database enforced the rule, or {@code null} when
   *     the rule was checked before the database was asked
   */
  protected RuleViolationException(String message, Throwable cause) {
    super(message, cause);
  }
}
