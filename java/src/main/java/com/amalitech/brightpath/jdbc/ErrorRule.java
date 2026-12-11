package com.amalitech.brightpath.jdbc;

import com.amalitech.brightpath.error.RuleViolationException;
import java.sql.SQLException;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Predicate;

/**
 * One business rule the database enforces, and the exception that explains its refusal.
 *
 * @param sqlState the SQLSTATE code the database reports
 * @param acceptsConstraint whether a failed constraint's name belongs to this rule
 * @param exceptionFactory makes the exception from a message and the original error
 */
public record ErrorRule(
    String sqlState,
    Predicate<String> acceptsConstraint,
    BiFunction<String, SQLException, RuleViolationException> exceptionFactory) {

  /** Refuses a rule with a missing part. */
  public ErrorRule {
    Objects.requireNonNull(sqlState, "sqlState");
    Objects.requireNonNull(acceptsConstraint, "acceptsConstraint");
    Objects.requireNonNull(exceptionFactory, "exceptionFactory");
  }

  /**
   * Returns whether a failure is this rule.
   *
   * @param failedSqlState the SQLSTATE code of the failure
   * @param failedConstraintName the constraint the failure names, or {@code null} if none
   * @return true if both match this rule
   */
  public boolean matchesFailure(String failedSqlState, String failedConstraintName) {
    return sqlState.equals(failedSqlState) && acceptsConstraint.test(failedConstraintName);
  }

  /**
   * Creates the exception that explains this rule's refusal.
   *
   * @param message what was being attempted and the database's explanation
   * @param failure the original error, kept as the cause
   * @return the exception
   */
  public RuleViolationException createException(String message, SQLException failure) {
    return exceptionFactory.apply(message, failure);
  }
}
