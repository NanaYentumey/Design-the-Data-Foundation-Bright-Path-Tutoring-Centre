package com.amalitech.brightpath.jdbc;

import com.amalitech.brightpath.error.DataAccessException;
import com.amalitech.brightpath.error.GuardianChangeRefusedException;
import com.amalitech.brightpath.error.MissingRateException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

/**
 * Turns a database refusal into an exception that names the business rule that was broken. Each
 * rule is one entry in {@link #RULES}; adding a rule does not change the translation itself.
 */
public final class SqlErrorTranslator {

  private static final String EXCLUSION_VIOLATION = "23P01";
  private static final String CHECK_VIOLATION = "23514";
  private static final String FOREIGN_KEY_VIOLATION = "23503";
  /** Raised by ON DELETE RESTRICT foreign keys, which name their constraint. */
  private static final String RESTRICT_VIOLATION = "23001";

  private static final List<Rule> RULES = List.of(
      new Rule(EXCLUSION_VIOLATION, "tutor_not_double_booked"::equals,
          TutorDoubleBookedException::new),
      new Rule(CHECK_VIOLATION, "session_within_capacity"::equals, SessionFullException::new),
      new Rule(CHECK_VIOLATION, "booking_has_rate"::equals, MissingRateException::new),
      new Rule(CHECK_VIOLATION, "student_guardian_fixed_once_booked"::equals,
          GuardianChangeRefusedException::new),
      new Rule(FOREIGN_KEY_VIOLATION, anyConstraint -> true, ReferentialIntegrityException::new),
      new Rule(RESTRICT_VIOLATION, Objects::nonNull, ReferentialIntegrityException::new));

  /**
   * Explains a database refusal.
   *
   * @param failure the database's error
   * @param purpose what was being attempted, for example "book a session"
   * @return an exception that names the broken rule when one is known, and keeps the original
   *     error as its cause
   */
  public DataAccessException translateDatabaseError(SQLException failure, String purpose) {
    String message = "Could not " + purpose + ": " + failure.getMessage();
    String constraintName = readConstraintName(failure);
    return RULES.stream()
        .filter(rule -> rule.matchesFailure(failure.getSQLState(), constraintName))
        .findFirst()
        .map(rule -> rule.createException(message, failure))
        .orElseGet(() -> new DataAccessException(message, failure));
  }

  private String readConstraintName(SQLException failure) {
    if (failure instanceof PSQLException postgresFailure) {
      ServerErrorMessage detail = postgresFailure.getServerErrorMessage();
      return detail == null ? null : detail.getConstraint();
    }
    return null;
  }

  /**
   * One database refusal and the exception that explains it to the caller.
   *
   * @param sqlState the SQLSTATE code the database reports
   * @param acceptsConstraint whether a failed constraint's name belongs to this rule
   * @param exceptionFactory makes the exception from a message and the original error
   */
  private record Rule(
      String sqlState,
      Predicate<String> acceptsConstraint,
      BiFunction<String, SQLException, DataAccessException> exceptionFactory) {

    boolean matchesFailure(String failedSqlState, String failedConstraintName) {
      return sqlState.equals(failedSqlState) && acceptsConstraint.test(failedConstraintName);
    }

    DataAccessException createException(String message, SQLException failure) {
      return exceptionFactory.apply(message, failure);
    }
  }
}
