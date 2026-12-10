package com.amalitech.brightpath.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.amalitech.brightpath.TestDatabase;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransactionRunnerTest {

  private static final String ADD_SUBJECT = "INSERT INTO subject (name) VALUES (?)";
  private static final String COUNT_ART =
      "SELECT count(*) FROM subject WHERE name = 'Art'";
  private static final int UNKNOWN_STAFF = 999;
  private static final int SEEDED_SESSION = 41;

  @BeforeEach
  void resetDatabase() {
    TestDatabase.reset();
  }

  @Test
  void inTransaction_commitsWorkThatSucceeds() {
    TestDatabase.transactions().inTransaction("add a subject", connection -> addArt(connection));

    assertEquals(1, TestDatabase.number(COUNT_ART));
  }

  @Test
  void inTransaction_rollsBackWorkThatFails() {
    IllegalStateException failure = new IllegalStateException("stop after the insert");

    IllegalStateException thrown = assertThrows(IllegalStateException.class,
        () -> TestDatabase.transactions().inTransaction("add a subject", connection -> {
          addArt(connection);
          throw failure;
        }));

    assertSame(failure, thrown);
    assertEquals(0, TestDatabase.number(COUNT_ART));
  }

  @Test
  void inTransaction_refusesAnUnknownStaffMember() {
    TransactionRunner unknownStaff =
        new TransactionRunner(TestDatabase.dataSource(), () -> UNKNOWN_STAFF);

    assertThrows(ReferentialIntegrityException.class, () -> unknownStaff.inTransaction(
        "cancel a session", connection -> {
          try (PreparedStatement statement = connection.prepareStatement(
              "UPDATE session SET status = 'CANCELLED' WHERE session_id = ?")) {
            statement.setInt(1, SEEDED_SESSION);
            return statement.executeUpdate();
          }
        }));
  }

  @Test
  void inTransaction_keepsARollbackFailureAlongsideTheOriginalError() {
    TransactionRunner runner = new TransactionRunner(dataSourceWhoseRollbackFails(), () -> 1);
    IllegalStateException failure = new IllegalStateException("work failed");

    IllegalStateException thrown = assertThrows(IllegalStateException.class,
        () -> runner.inTransaction("do work", connection -> {
          throw failure;
        }));

    assertSame(failure, thrown);
    assertInstanceOf(SQLException.class, thrown.getSuppressed()[0]);
  }

  private static Integer addArt(Connection connection) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(ADD_SUBJECT)) {
      statement.setString(1, "Art");
      return statement.executeUpdate();
    }
  }

  /** A data source whose connections accept everything except rollback, which fails. */
  private static DataSource dataSourceWhoseRollbackFails() {
    PreparedStatement statement = proxy(PreparedStatement.class, null);
    Connection connection = proxy(Connection.class, statement);
    return proxy(DataSource.class, connection);
  }

  private static <T> T proxy(Class<T> type, Object returned) {
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
        (target, method, arguments) -> {
          if (method.getName().equals("rollback")) {
            throw new SQLException("rollback failed");
          }
          if (method.getReturnType() == boolean.class) {
            return false;
          }
          return method.getReturnType().isPrimitive() ? null : returned;
        }));
  }
}
