package com.amalitech.brightpath.jdbc;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Database work to run inside a transaction. The connection belongs to the transaction: the work
 * must not close it or keep it.
 *
 * @param <T> the result of the work
 */
@FunctionalInterface
public interface SqlWork<T> {

  /**
   * Runs the work.
   *
   * @param connection the transaction's connection
   * @return the result
   * @throws SQLException if the database refuses the work
   */
  T run(Connection connection) throws SQLException;
}
