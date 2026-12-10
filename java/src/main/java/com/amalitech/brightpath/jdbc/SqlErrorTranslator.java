package com.amalitech.brightpath.jdbc;

import com.amalitech.brightpath.error.DataAccessException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import java.sql.SQLException;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

/** Turns a database refusal into an exception that names the business rule that was broken. */
final class SqlErrorTranslator {

  private static final String EXCLUSION_VIOLATION = "23P01";
  private static final String CHECK_VIOLATION = "23514";
  private static final String FOREIGN_KEY_VIOLATION = "23503";
  /** Raised by ON DELETE RESTRICT foreign keys, which name their constraint. */
  private static final String RESTRICT_VIOLATION = "23001";
  private static final String DOUBLE_BOOKING_RULE = "tutor_not_double_booked";
  private static final String CAPACITY_RULE = "session_within_capacity";

  private SqlErrorTranslator() {}

  static DataAccessException translate(SQLException failure, String purpose) {
    String message = "Could not " + purpose + ": " + failure.getMessage();
    String constraint = constraintName(failure);
    if (EXCLUSION_VIOLATION.equals(failure.getSQLState())
        && DOUBLE_BOOKING_RULE.equals(constraint)) {
      return new TutorDoubleBookedException(message, failure);
    }
    if (CHECK_VIOLATION.equals(failure.getSQLState()) && CAPACITY_RULE.equals(constraint)) {
      return new SessionFullException(message, failure);
    }
    if (isBrokenLink(failure.getSQLState(), constraint)) {
      return new ReferentialIntegrityException(message, failure);
    }
    return new DataAccessException(message, failure);
  }

  private static boolean isBrokenLink(String sqlState, String constraint) {
    return FOREIGN_KEY_VIOLATION.equals(sqlState)
        || (RESTRICT_VIOLATION.equals(sqlState) && constraint != null);
  }

  private static String constraintName(SQLException failure) {
    if (failure instanceof PSQLException postgresFailure) {
      ServerErrorMessage detail = postgresFailure.getServerErrorMessage();
      return detail == null ? null : detail.getConstraint();
    }
    return null;
  }
}
