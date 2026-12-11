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
      new Rule(FOREIGN_KEY_VIOLATION, constraint -> true, ReferentialIntegrityException::new),
      new Rule(RESTRICT_VIOLATION, Objects::nonNull, ReferentialIntegrityException::new));

  /**
   * Explains a database refusal.
   *
   * @param failure the database's error
   * @param purpose what was being attempted, for example "book a session"
   * @return an exception that names the broken rule when one is known, and keeps the original
   *     error as its cause
   */
  public DataAccessException translate(SQLException failure, String purpose) {
    String message = "Could not " + purpose + ": " + failure.getMessage();
    String constraint = readConstraintName(failure);
    return RULES.stream()
        .filter(rule -> rule.matches(failure.getSQLState(), constraint))
        .findFirst()
        .map(rule -> rule.exception().apply(message, failure))
        .orElseGet(() -> new DataAccessException(message, failure));
  }

  private String readConstraintName(SQLException failure) {
    if (failure instanceof PSQLException postgresFailure) {
      ServerErrorMessage detail = postgresFailure.getServerErrorMessage();
      return detail == null ? null : detail.getConstraint();
    }
    return null;
  }

  /** One database refusal and the exception that explains it to the caller. */
  private record Rule(
      String sqlState,
      Predicate<String> constraint,
      BiFunction<String, SQLException, DataAccessException> exception) {

    boolean matches(String failedSqlState, String failedConstraint) {
      return sqlState.equals(failedSqlState) && constraint.test(failedConstraint);
    }
  }
}
