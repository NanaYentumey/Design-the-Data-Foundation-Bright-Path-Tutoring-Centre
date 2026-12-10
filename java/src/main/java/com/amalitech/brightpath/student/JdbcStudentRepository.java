package com.amalitech.brightpath.student;

import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.jdbc.TransactionRunner;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Stores students in PostgreSQL. Every statement is parameterised. */
public final class JdbcStudentRepository implements StudentRepository {

  private static final String RECORD_TYPE = "Student";
  private static final String INSERT = """
      INSERT INTO student (full_name, guardian_id)
      VALUES (?, ?)
      RETURNING student_id, full_name, guardian_id, active""";
  private static final String SELECT_BY_ID = """
      SELECT student_id, full_name, guardian_id, active
      FROM student
      WHERE student_id = ?""";
  private static final String SELECT_ALL = """
      SELECT student_id, full_name, guardian_id, active
      FROM student
      ORDER BY full_name, student_id""";
  private static final String UPDATE = """
      UPDATE student
      SET full_name = ?, guardian_id = ?
      WHERE student_id = ?
      RETURNING student_id, full_name, guardian_id, active""";
  private static final String DEACTIVATE =
      "UPDATE student SET active = false WHERE student_id = ?";
  private static final String DELETE = "DELETE FROM student WHERE student_id = ?";

  private final TransactionRunner transactions;

  /**
   * Creates the repository.
   *
   * @param transactions runs each operation in its own transaction
   */
  public JdbcStudentRepository(TransactionRunner transactions) {
    this.transactions = transactions;
  }

  @Override
  public Student create(StudentDetails details) {
    return transactions.inTransaction("add student " + details.fullName(), connection -> {
      try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
        statement.setString(1, details.fullName());
        statement.setInt(2, details.guardianId());
        return readOne(statement).orElseThrow(
            () -> new IllegalStateException("INSERT ... RETURNING returned no student row"));
      }
    });
  }

  @Override
  public Optional<Student> findById(int studentId) {
    return transactions.inTransaction("find student " + studentId, connection -> {
      try (PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID)) {
        statement.setInt(1, studentId);
        return readOne(statement);
      }
    });
  }

  @Override
  public List<Student> findAll() {
    return transactions.inTransaction("list students", connection -> {
      try (PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
          ResultSet rows = statement.executeQuery()) {
        List<Student> students = new ArrayList<>();
        while (rows.next()) {
          students.add(toStudent(rows));
        }
        return students;
      }
    });
  }

  @Override
  public Student update(int studentId, StudentDetails details) {
    return transactions.inTransaction("update student " + studentId, connection -> {
      try (PreparedStatement statement = connection.prepareStatement(UPDATE)) {
        statement.setString(1, details.fullName());
        statement.setInt(2, details.guardianId());
        statement.setInt(3, studentId);
        return readOne(statement)
            .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, studentId));
      }
    });
  }

  @Override
  public void deactivate(int studentId) {
    transactions.inTransaction("deactivate student " + studentId,
        connection -> changeOne(connection, DEACTIVATE, studentId));
  }

  @Override
  public void delete(int studentId) {
    transactions.inTransaction("delete student " + studentId,
        connection -> changeOne(connection, DELETE, studentId));
  }

  private static Void changeOne(Connection connection, String sql, int studentId)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setInt(1, studentId);
      if (statement.executeUpdate() == 0) {
        throw new RecordNotFoundException(RECORD_TYPE, studentId);
      }
      return null;
    }
  }

  private static Optional<Student> readOne(PreparedStatement statement) throws SQLException {
    try (ResultSet rows = statement.executeQuery()) {
      return rows.next() ? Optional.of(toStudent(rows)) : Optional.empty();
    }
  }

  private static Student toStudent(ResultSet row) throws SQLException {
    return new Student(
        row.getInt("student_id"),
        row.getString("full_name"),
        row.getInt("guardian_id"),
        row.getBoolean("active"));
  }
}
