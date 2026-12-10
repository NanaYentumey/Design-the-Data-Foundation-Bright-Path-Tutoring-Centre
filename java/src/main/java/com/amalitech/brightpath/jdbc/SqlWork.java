package com.amalitech.brightpath.jdbc;

import java.sql.SQLException;

/**
 * Database work to run inside a transaction.
 *
 * @param <T> the result of the work
 */
@FunctionalInterface
public interface SqlWork<T> {

  /**
   * Runs the work.
   *
   * @param sql runs statements on the transaction's connection
   * @return the result
   * @throws SQLException if the database refuses the work
   */
  T run(Sql sql) throws SQLException;
}
