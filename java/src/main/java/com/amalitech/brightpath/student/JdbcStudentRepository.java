package com.amalitech.brightpath.student;

import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.jdbc.RowMapper;
import com.amalitech.brightpath.jdbc.Transactions;
import java.util.List;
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
  private static final String UPDATE =
      "UPDATE student SET full_name = ?, guardian_id = ? WHERE student_id = ? RETURNING "
          + COLUMNS;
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
    this.transactions = transactions;
  }

  @Override
  public Student create(StudentDetails details) {
    return transactions.runInTransaction("add student " + details.fullName(), sql ->
        sql.queryOneRow(INSERT, TO_STUDENT, details.fullName(), details.guardianId())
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
  public Student update(int studentId, StudentDetails details) {
    return transactions.runInTransaction("update student " + studentId, sql ->
        sql.queryOneRow(UPDATE, TO_STUDENT, details.fullName(), details.guardianId(), studentId)
            .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, studentId)));
  }

  @Override
  public void deactivate(int studentId) {
    changeExactlyOneStudent("deactivate student " + studentId, DEACTIVATE, studentId);
  }

  @Override
  public void delete(int studentId) {
    changeExactlyOneStudent("delete student " + studentId, DELETE, studentId);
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
