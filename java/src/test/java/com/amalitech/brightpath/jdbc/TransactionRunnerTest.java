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
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransactionRunnerTest {

  private static final String ADD_SUBJECT = "INSERT INTO subject (name) VALUES (?)";
  private static final String COUNT_ART = "SELECT count(*) FROM subject WHERE name = 'Art'";
  private static final String CANCEL_SESSION =
      "UPDATE session SET status = 'CANCELLED' WHERE session_id = ?";
  private static final int UNKNOWN_STAFF = 999;
  private static final int SEEDED_SESSION = 41;

  @BeforeEach
  void resetDatabase() {
    TestDatabase.reset();
  }

  @Test
  void inTransaction_commitsWorkThatSucceeds() {
    TestDatabase.transactions().inTransaction("add a subject",
        sql -> sql.update(ADD_SUBJECT, "Art"));

    assertEquals(1, TestDatabase.number(COUNT_ART));
  }

  @Test
  void inTransaction_rollsBackWorkThatFails() {
    IllegalStateException failure = new IllegalStateException("stop after the insert");

    IllegalStateException thrown = assertThrows(IllegalStateException.class,
        () -> TestDatabase.transactions().inTransaction("add a subject", sql -> {
          sql.update(ADD_SUBJECT, "Art");
          throw failure;
        }));

    assertSame(failure, thrown);
    assertEquals(0, TestDatabase.number(COUNT_ART));
  }

  @Test
  void inTransaction_refusesAnUnknownStaffMember() {
    Transactions unknownStaff = new TransactionRunner(TestDatabase.dataSource(),
        () -> UNKNOWN_STAFF, new SqlErrorTranslator());

    assertThrows(ReferentialIntegrityException.class, () -> unknownStaff.inTransaction(
        "cancel a session", sql -> sql.update(CANCEL_SESSION, SEEDED_SESSION)));
  }

  @Test
  void inTransaction_keepsARollbackFailureAlongsideTheOriginalError() {
    Transactions runner = new TransactionRunner(dataSourceWhoseRollbackFails(), () -> 1,
        new SqlErrorTranslator());
    IllegalStateException failure = new IllegalStateException("work failed");

    IllegalStateException thrown = assertThrows(IllegalStateException.class,
        () -> runner.inTransaction("do work", sql -> {
          throw failure;
        }));

    assertSame(failure, thrown);
    assertInstanceOf(SQLException.class, thrown.getSuppressed()[0]);
  }

  /** A data source whose connections accept everything except rollback, which fails. */
  private static DataSource dataSourceWhoseRollbackFails() {
    ResultSet noRows = proxy(ResultSet.class, null);
    PreparedStatement statement = proxy(PreparedStatement.class, noRows);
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
