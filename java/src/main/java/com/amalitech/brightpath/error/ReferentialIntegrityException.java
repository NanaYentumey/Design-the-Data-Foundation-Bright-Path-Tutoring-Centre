package com.amalitech.brightpath.error;

/**
 * Thrown when a change would break a link between records: it points at a record that does not
 * exist, or removes a record that others still depend on, such as a student who has sessions.
 * Records with history are deactivated rather than deleted.
 */
public final class ReferentialIntegrityException extends RuleViolationException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the change that was refused and the database's explanation
   * @param cause the database's foreign-key error
   */
  public ReferentialIntegrityException(String message, Throwable cause) {
    super(message, cause);
  }
}
