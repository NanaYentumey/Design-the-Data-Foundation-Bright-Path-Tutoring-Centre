package com.amalitech.brightpath.jdbc;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;

/**
 * Runs database work in one transaction on behalf of a staff member. The transaction commits
 * when the work succeeds and rolls back when anything fails, and the connection is always closed.
 * The staff member is passed to the database so its audit trigger records who made each change.
 */
public final class TransactionRunner {

  private static final String IDENTIFY_STAFF =
      "SELECT set_config('brightpath.staff_id', ?, true)";

  private final DataSource dataSource;
  private final CurrentStaff currentStaff;

  /**
   * Creates a runner.
   *
   * @param dataSource where connections come from
   * @param currentStaff who the changes are made on behalf of
   */
  public TransactionRunner(DataSource dataSource, CurrentStaff currentStaff) {
    this.dataSource = dataSource;
    this.currentStaff = currentStaff;
  }

  /**
   * Runs the work in a new transaction.
   *
   * @param purpose what the work does, used in error messages, for example "book a session"
   * @param work the work
   * @param <T> the result of the work
   * @return the result
   * @throws com.amalitech.brightpath.error.DataAccessException if the database refuses the work;
   *     exceptions the work throws itself reach the caller unchanged
   */
  public <T> T inTransaction(String purpose, SqlWork<T> work) {
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      return commitOrRollBack(connection, work);
    } catch (SQLException e) {
      throw SqlErrorTranslator.translate(e, purpose);
    }
  }

  private <T> T commitOrRollBack(Connection connection, SqlWork<T> work) throws SQLException {
    try {
      identifyStaff(connection);
      T result = work.run(connection);
      connection.commit();
      return result;
    } catch (SQLException | RuntimeException e) {
      rollBack(connection, e);
      throw e;
    }
  }

  private void identifyStaff(Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(IDENTIFY_STAFF)) {
      statement.setString(1, Integer.toString(currentStaff.staffId()));
      statement.execute();
    }
  }

  private static void rollBack(Connection connection, Exception failure) {
    try {
      connection.rollback();
    } catch (SQLException rollbackFailure) {
      failure.addSuppressed(rollbackFailure);
    }
  }
}
