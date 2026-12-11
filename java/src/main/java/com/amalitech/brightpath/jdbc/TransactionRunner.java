package com.amalitech.brightpath.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;

/**
 * Runs database work in one JDBC transaction on behalf of a staff member. The transaction
 * commits when the work succeeds and rolls back when anything fails, and the connection is always
 * closed. The staff member is passed to the database so its audit trigger records who made each
 * change.
 */
public final class TransactionRunner implements Transactions {

  private static final String IDENTIFY_STAFF =
      "SELECT set_config('brightpath.staff_id', ?, true)";

  private final DataSource dataSource;
  private final CurrentStaff currentStaff;
  private final SqlErrorTranslator errors;

  /**
   * Creates a runner.
   *
   * @param dataSource where connections come from
   * @param currentStaff who the changes are made on behalf of
   * @param errors turns database refusals into exceptions that name the broken rule
   */
  public TransactionRunner(DataSource dataSource, CurrentStaff currentStaff,
      SqlErrorTranslator errors) {
    this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    this.currentStaff = Objects.requireNonNull(currentStaff, "currentStaff");
    this.errors = Objects.requireNonNull(errors, "errors");
  }

  @Override
  public <T> T runInTransaction(String purpose, SqlWork<T> work) {
    Objects.requireNonNull(purpose, "purpose");
    Objects.requireNonNull(work, "work");
    try (Connection connection = dataSource.getConnection()) {
      connection.setAutoCommit(false);
      return commitOrRollBack(connection, work);
    } catch (SQLException e) {
      throw errors.translateDatabaseError(e, purpose);
    }
  }

  private <T> T commitOrRollBack(Connection connection, SqlWork<T> work) throws SQLException {
    try {
      Sql sql = new Sql(connection);
      identifyStaff(sql);
      T result = work.run(sql);
      connection.commit();
      return result;
    } catch (SQLException | RuntimeException e) {
      rollBack(connection, e);
      throw e;
    }
  }

  private void identifyStaff(Sql sql) throws SQLException {
    sql.queryOneRow(IDENTIFY_STAFF, row -> row.getString(1),
        Integer.toString(currentStaff.staffId()));
  }

  private void rollBack(Connection connection, Exception failure) {
    try {
      connection.rollback();
    } catch (SQLException rollbackFailure) {
      failure.addSuppressed(rollbackFailure);
    }
  }
}
