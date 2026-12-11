package com.amalitech.brightpath.jdbc;

import com.amalitech.brightpath.error.BrightPathException;
import com.amalitech.brightpath.error.DataAccessException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;

/**
 * Turns a database refusal into the exception for the business rule it broke. The translator is
 * given the rules it recognises, so a new rule never changes this class; see
 * {@link KnownErrorRules}.
 */
public final class SqlErrorTranslator {

  private final List<ErrorRule> rules;

  /**
   * Creates a translator.
   *
   * @param rules the refusals to recognise, most specific first
   */
  public SqlErrorTranslator(List<ErrorRule> rules) {
    this.rules = List.copyOf(Objects.requireNonNull(rules, "rules"));
  }

  /**
   * Explains a database refusal.
   *
   * @param failure the database's error
   * @param purpose what was being attempted, for example "book a session"
   * @return the rule violation for the first rule the failure matches, or a
   *     {@link DataAccessException} if it matches none, meaning the database itself failed;
   *     either way the original error is its cause
   */
  public BrightPathException translateDatabaseError(SQLException failure, String purpose) {
    String message = "Could not " + purpose + ": " + failure.getMessage();
    String constraintName = readConstraintName(failure);
    return rules.stream()
        .filter(rule -> rule.matchesFailure(failure.getSQLState(), constraintName))
        .findFirst()
        .<BrightPathException>map(rule -> rule.createException(message, failure))
        .orElseGet(() -> new DataAccessException(message, failure));
  }

  private String readConstraintName(SQLException failure) {
    if (failure instanceof PSQLException postgresFailure) {
      ServerErrorMessage detail = postgresFailure.getServerErrorMessage();
      return detail == null ? null : detail.getConstraint();
    }
    return null;
  }
}
