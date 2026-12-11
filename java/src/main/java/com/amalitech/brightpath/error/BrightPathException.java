package com.amalitech.brightpath.error;

/**
 * Thrown when the data layer cannot do what was asked. It has two kinds, which callers handle
 * differently:
 *
 * <ul>
 *   <li>{@link RuleViolationException}: a business rule refused the change. Trying again will
 *       give the same answer; the request itself must change.
 *   <li>{@link DataAccessException}: the database failed for another reason, such as a lost
 *       connection. Trying again later may succeed.
 * </ul>
 *
 * <p>{@link RecordNotFoundException} is neither: the request named something that does not exist.
 */
public abstract sealed class BrightPathException extends RuntimeException
    permits RuleViolationException, DataAccessException, RecordNotFoundException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message what was being attempted and why it failed
   * @param cause the original error, or {@code null} if the failure was detected before the
   *     database was asked
   */
  protected BrightPathException(String message, Throwable cause) {
    super(message, cause);
  }
}
