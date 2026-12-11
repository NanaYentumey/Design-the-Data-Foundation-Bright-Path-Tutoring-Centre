package com.amalitech.brightpath.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Runs parameterised SQL on one transaction's connection. Statements are fixed text with
 * {@code ?} placeholders, and every value is bound as a parameter, never joined into the SQL.
 * Each statement and result set is closed before the method returns, also when it fails.
 */
public final class Sql {

  private final Connection connection;

  /**
   * Creates the runner for one transaction. Only {@link TransactionRunner} creates it, so the
   * connection stays owned by the transaction.
   *
   * @param connection the transaction's connection
   */
  Sql(Connection connection) {
    this.connection = Objects.requireNonNull(connection, "connection");
  }

  /**
   * Runs an INSERT, UPDATE or DELETE.
   *
   * @param statement fixed SQL with {@code ?} placeholders
   * @param values the values for the placeholders, in order
   * @return how many rows it changed
   * @throws SQLException if the database refuses the statement
   */
  public int changeRows(String statement, Object... values) throws SQLException {
    Objects.requireNonNull(statement, "statement");
    try (PreparedStatement prepared = connection.prepareStatement(statement)) {
      bindPlaceholderValues(prepared, values);
      return prepared.executeUpdate();
    }
  }

  /**
   * Runs a query that returns at most one row, such as a lookup by key.
   *
   * @param query fixed SQL with {@code ?} placeholders
   * @param mapper turns the row into a value
   * @param values the values for the placeholders, in order
   * @param <T> the value each row becomes
   * @return the mapped row, or an empty result if there is none
   * @throws SQLException if the database refuses the query
   */
  public <T> Optional<T> queryOneRow(String query, RowMapper<T> mapper, Object... values)
      throws SQLException {
    return queryAllRows(query, mapper, values).stream().findFirst();
  }

  /**
   * Runs a query and maps every row, in the order the database returns them.
   *
   * @param query fixed SQL with {@code ?} placeholders
   * @param mapper turns each row into a value
   * @param values the values for the placeholders, in order
   * @param <T> the value each row becomes
   * @return the mapped rows
   * @throws SQLException if the database refuses the query
   */
  public <T> List<T> queryAllRows(String query, RowMapper<T> mapper, Object... values)
      throws SQLException {
    Objects.requireNonNull(query, "query");
    Objects.requireNonNull(mapper, "mapper");
    try (PreparedStatement prepared = connection.prepareStatement(query)) {
      bindPlaceholderValues(prepared, values);
      try (ResultSet rows = prepared.executeQuery()) {
        List<T> mapped = new ArrayList<>();
        while (rows.next()) {
          mapped.add(mapper.mapRow(rows));
        }
        return mapped;
      }
    }
  }

  private void bindPlaceholderValues(PreparedStatement prepared, Object... values)
      throws SQLException {
    for (int i = 0; i < values.length; i++) {
      prepared.setObject(i + 1, values[i]);
    }
  }
}
