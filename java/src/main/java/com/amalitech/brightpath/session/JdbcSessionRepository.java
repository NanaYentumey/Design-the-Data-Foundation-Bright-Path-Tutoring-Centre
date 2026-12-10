package com.amalitech.brightpath.session;

import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.jdbc.TransactionRunner;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Stores sessions in PostgreSQL. Every statement is parameterised. The double-booking and
 * capacity rules are enforced by the database itself, and this class reports their refusals as
 * {@link com.amalitech.brightpath.error.TutorDoubleBookedException} and
 * {@link com.amalitech.brightpath.error.SessionFullException}. Whether a change is allowed at all
 * is decided by {@link Session}; this class locks the session first so the decision cannot go
 * stale before the change is written.
 */
public final class JdbcSessionRepository implements SessionRepository {

  private static final String RECORD_TYPE = "Session";
  private static final String INSERT_SESSION = """
      INSERT INTO session (tutor_id, subject_id, starts_at, duration_min, capacity,
                           rescheduled_from_id)
      VALUES (?, ?, ?, ?, ?, ?)
      RETURNING session_id""";
  private static final String INSERT_PARTICIPANT = """
      INSERT INTO session_participant (session_id, student_id)
      VALUES (?, ?)""";
  private static final String COPY_PARTICIPANTS = """
      INSERT INTO session_participant (session_id, student_id)
      SELECT ?, student_id
      FROM session_participant
      WHERE session_id = ? AND attendance <> 'CANCELLED'""";
  private static final String SELECT_SESSION = """
      SELECT session_id, tutor_id, subject_id, starts_at, duration_min, capacity, status,
             rescheduled_from_id
      FROM session
      WHERE session_id = ?""";
  private static final String SELECT_SESSION_FOR_UPDATE = """
      SELECT session_id, tutor_id, subject_id, starts_at, duration_min, capacity, status,
             rescheduled_from_id
      FROM session
      WHERE session_id = ?
      FOR UPDATE""";
  private static final String SELECT_PARTICIPANTS = """
      SELECT student_id, attendance
      FROM session_participant
      WHERE session_id = ?
      ORDER BY student_id""";
  private static final String SELECT_TUTOR_DAY = """
      SELECT session_id
      FROM session
      WHERE tutor_id = ? AND starts_at >= ? AND starts_at < ?
      ORDER BY starts_at, session_id""";
  private static final String UPDATE_STATUS = """
      UPDATE session
      SET status = ?
      WHERE session_id = ?""";
  private static final String UPDATE_ATTENDANCE = """
      UPDATE session_participant
      SET attendance = ?
      WHERE session_id = ? AND student_id = ?""";
  private static final String DELETE_SESSION = """
      DELETE FROM session
      WHERE session_id = ?""";

  private final TransactionRunner transactions;

  /**
   * Creates the repository.
   *
   * @param transactions runs each operation in its own transaction
   */
  public JdbcSessionRepository(TransactionRunner transactions) {
    this.transactions = transactions;
  }

  @Override
  public Session book(Booking booking) {
    return transactions.inTransaction("book a session", connection -> {
      int sessionId = insertSession(connection, NewSession.from(booking));
      for (int studentId : booking.studentIds()) {
        insertParticipant(connection, sessionId, studentId);
      }
      return load(connection, sessionId);
    });
  }

  @Override
  public Optional<Session> findById(int sessionId) {
    return transactions.inTransaction("find session " + sessionId,
        connection -> query(connection, SELECT_SESSION, sessionId));
  }

  @Override
  public List<Session> findForTutorOn(int tutorId, LocalDate day) {
    return transactions.inTransaction("list tutor " + tutorId + "'s sessions", connection -> {
      List<Session> sessions = new ArrayList<>();
      for (int sessionId : sessionIdsForTutorOn(connection, tutorId, day)) {
        sessions.add(load(connection, sessionId));
      }
      return sessions;
    });
  }

  @Override
  public Session reschedule(int sessionId, LocalDateTime newStart) {
    return transactions.inTransaction("reschedule session " + sessionId, connection -> {
      Session old = lock(connection, sessionId);
      old.checkCanBeRescheduled();
      updateStatus(connection, sessionId, SessionStatus.RESCHEDULED);
      int newSessionId = insertSession(connection, NewSession.replacing(old, newStart));
      copyParticipants(connection, sessionId, newSessionId);
      return load(connection, newSessionId);
    });
  }

  @Override
  public Session markCompleted(int sessionId) {
    return changeStatus(sessionId, SessionStatus.COMPLETED, "completed");
  }

  @Override
  public Session cancel(int sessionId) {
    return changeStatus(sessionId, SessionStatus.CANCELLED, "cancelled");
  }

  @Override
  public Session recordAttendance(int sessionId, int studentId, Attendance attendance) {
    return transactions.inTransaction("record attendance for session " + sessionId,
        connection -> {
          lock(connection, sessionId).checkCanRecord(attendance);
          updateAttendance(connection, sessionId, studentId, attendance);
          return load(connection, sessionId);
        });
  }

  @Override
  public void deleteBookingMadeInError(int sessionId) {
    transactions.inTransaction("remove session " + sessionId, connection -> {
      lock(connection, sessionId).checkCanBeRemoved();
      try (PreparedStatement statement = connection.prepareStatement(DELETE_SESSION)) {
        statement.setInt(1, sessionId);
        statement.executeUpdate();
      }
      return null;
    });
  }

  private Session changeStatus(int sessionId, SessionStatus target, String change) {
    return transactions.inTransaction("mark session " + sessionId + " " + change, connection -> {
      lock(connection, sessionId).checkCanBe(change);
      updateStatus(connection, sessionId, target);
      return load(connection, sessionId);
    });
  }

  /** The columns of a new session row. */
  private record NewSession(Slot slot, int capacity, Integer replacesSessionId) {

    static NewSession from(Booking booking) {
      return new NewSession(booking.slot(), booking.capacity(), null);
    }

    static NewSession replacing(Session old, LocalDateTime newStart) {
      return new NewSession(old.slot().movedTo(newStart), old.capacity(), old.id());
    }
  }

  private static int insertSession(Connection connection, NewSession session)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(INSERT_SESSION)) {
      statement.setInt(1, session.slot().tutorId());
      statement.setInt(2, session.slot().subjectId());
      statement.setObject(3, session.slot().startsAt());
      statement.setInt(4, session.slot().durationMinutes());
      statement.setInt(5, session.capacity());
      statement.setObject(6, session.replacesSessionId(), Types.INTEGER);
      try (ResultSet rows = statement.executeQuery()) {
        rows.next();
        return rows.getInt("session_id");
      }
    }
  }

  private static void insertParticipant(Connection connection, int sessionId, int studentId)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(INSERT_PARTICIPANT)) {
      statement.setInt(1, sessionId);
      statement.setInt(2, studentId);
      statement.executeUpdate();
    }
  }

  private static void copyParticipants(Connection connection, int fromSessionId,
      int toSessionId) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(COPY_PARTICIPANTS)) {
      statement.setInt(1, toSessionId);
      statement.setInt(2, fromSessionId);
      statement.executeUpdate();
    }
  }

  private static void updateStatus(Connection connection, int sessionId, SessionStatus status)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(UPDATE_STATUS)) {
      statement.setString(1, status.name());
      statement.setInt(2, sessionId);
      statement.executeUpdate();
    }
  }

  private static void updateAttendance(Connection connection, int sessionId, int studentId,
      Attendance attendance) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(UPDATE_ATTENDANCE)) {
      statement.setString(1, attendance.name());
      statement.setInt(2, sessionId);
      statement.setInt(3, studentId);
      if (statement.executeUpdate() == 0) {
        throw new RecordNotFoundException("Booking of student " + studentId + " in session",
            sessionId);
      }
    }
  }

  private static List<Integer> sessionIdsForTutorOn(Connection connection, int tutorId,
      LocalDate day) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(SELECT_TUTOR_DAY)) {
      statement.setInt(1, tutorId);
      statement.setObject(2, day.atStartOfDay());
      statement.setObject(3, day.plusDays(1).atStartOfDay());
      try (ResultSet rows = statement.executeQuery()) {
        List<Integer> sessionIds = new ArrayList<>();
        while (rows.next()) {
          sessionIds.add(rows.getInt("session_id"));
        }
        return sessionIds;
      }
    }
  }

  private static Session load(Connection connection, int sessionId) throws SQLException {
    return query(connection, SELECT_SESSION, sessionId)
        .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, sessionId));
  }

  private static Session lock(Connection connection, int sessionId) throws SQLException {
    return query(connection, SELECT_SESSION_FOR_UPDATE, sessionId)
        .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, sessionId));
  }

  private static Optional<Session> query(Connection connection, String sql, int sessionId)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setInt(1, sessionId);
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next()) {
          return Optional.empty();
        }
        return Optional.of(toSession(rows, participants(connection, sessionId)));
      }
    }
  }

  private static List<Participant> participants(Connection connection, int sessionId)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(SELECT_PARTICIPANTS)) {
      statement.setInt(1, sessionId);
      try (ResultSet rows = statement.executeQuery()) {
        List<Participant> participants = new ArrayList<>();
        while (rows.next()) {
          participants.add(new Participant(rows.getInt("student_id"),
              Attendance.valueOf(rows.getString("attendance"))));
        }
        return participants;
      }
    }
  }

  private static Session toSession(ResultSet row, List<Participant> participants)
      throws SQLException {
    Slot slot = new Slot(
        row.getInt("tutor_id"),
        row.getInt("subject_id"),
        row.getObject("starts_at", LocalDateTime.class),
        row.getInt("duration_min"));
    return new Session(
        row.getInt("session_id"),
        slot,
        row.getInt("capacity"),
        SessionStatus.valueOf(row.getString("status")),
        row.getObject("rescheduled_from_id", Integer.class),
        participants);
  }
}
