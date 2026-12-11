package com.amalitech.brightpath.student;

import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.jdbc.RowMapper;
import com.amalitech.brightpath.jdbc.Transactions;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Stores students in PostgreSQL. The SQL below is assembled only from these fixed constants;
 * every value comes in through a {@code ?} placeholder, never by joining it into the text.
 */
public final class JdbcStudentRepository implements StudentRepository {

  private static final String RECORD_TYPE = "Student";
  private static final String COLUMNS = "student_id, full_name, guardian_id, active";
  private static final String INSERT =
      "INSERT INTO student (full_name, guardian_id) VALUES (?, ?) RETURNING " + COLUMNS;
  private static final String SELECT_BY_ID =
      "SELECT " + COLUMNS + " FROM student WHERE student_id = ?";
  private static final String SELECT_ALL =
      "SELECT " + COLUMNS + " FROM student ORDER BY full_name, student_id";
  private static final String RENAME =
      "UPDATE student SET full_name = ? WHERE student_id = ? RETURNING " + COLUMNS;
  private static final String MOVE_TO_GUARDIAN =
      "UPDATE student SET guardian_id = ? WHERE student_id = ? RETURNING " + COLUMNS;
  private static final String DEACTIVATE =
      "UPDATE student SET active = false WHERE student_id = ?";
  private static final String DELETE = "DELETE FROM student WHERE student_id = ?";
  private static final RowMapper<Student> TO_STUDENT = row -> new Student(
      row.getInt("student_id"),
      row.getString("full_name"),
      row.getInt("guardian_id"),
      row.getBoolean("active"));

  private final Transactions transactions;

  /**
   * Creates the repository.
   *
   * @param transactions runs each operation in its own transaction
   */
  public JdbcStudentRepository(Transactions transactions) {
    this.transactions = Objects.requireNonNull(transactions, "transactions");
  }

  @Override
  public Student create(NewStudent student) {
    Objects.requireNonNull(student, "student");
    return transactions.runInTransaction("add student " + student.name().value(), sql ->
        sql.queryOneRow(INSERT, TO_STUDENT, student.name().value(), student.guardianId())
            .orElseThrow(() -> new IllegalStateException("INSERT returned no student row")));
  }

  @Override
  public Optional<Student> findById(int studentId) {
    return transactions.runInTransaction("find student " + studentId,
        sql -> sql.queryOneRow(SELECT_BY_ID, TO_STUDENT, studentId));
  }

  @Override
  public List<Student> findAll() {
    return transactions.runInTransaction("list students",
        sql -> sql.queryAllRows(SELECT_ALL, TO_STUDENT));
  }

  @Override
  public Student rename(int studentId, StudentName newName) {
    Objects.requireNonNull(newName, "newName");
    return changeOneStudentAndReturnIt("rename student " + studentId, RENAME, newName.value(),
        studentId);
  }

  @Override
  public Student moveToGuardian(int studentId, int guardianId) {
    return changeOneStudentAndReturnIt("move student " + studentId + " to guardian " + guardianId,
        MOVE_TO_GUARDIAN, guardianId, studentId);
  }

  @Override
  public void deactivate(int studentId) {
    changeExactlyOneStudent("deactivate student " + studentId, DEACTIVATE, studentId);
  }

  @Override
  public void deleteAddedInError(int studentId) {
    changeExactlyOneStudent("delete student " + studentId, DELETE, studentId);
  }

  private Student changeOneStudentAndReturnIt(String purpose, String statement, Object newValue,
      int studentId) {
    return transactions.runInTransaction(purpose, sql ->
        sql.queryOneRow(statement, TO_STUDENT, newValue, studentId)
            .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, studentId)));
  }

  private void changeExactlyOneStudent(String purpose, String statement, int studentId) {
    transactions.runInTransaction(purpose, sql -> {
      if (sql.changeRows(statement, studentId) == 0) {
        throw new RecordNotFoundException(RECORD_TYPE, studentId);
      }
      return null;
    });
  }
}
