package com.amalitech.brightpath.session;

import com.amalitech.brightpath.error.InvalidSessionChangeException;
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
 * capacity rules are enforced by the database itself; this class reports their refusals as
 * {@link com.amalitech.brightpath.error.TutorDoubleBookedException} and
 * {@link com.amalitech.brightpath.error.SessionFullException}.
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
  private static final String DELETE_BOOKING = """
      DELETE FROM session
      WHERE session_id = ?""";
  private static final String COUNT_RECORDED_ATTENDANCE = """
      SELECT count(*)
      FROM session_participant
      WHERE session_id = ? AND attendance <> 'BOOKED'""";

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
      int sessionId = insertSession(connection, booking.slot(), booking.capacity(), null);
      for (int studentId : booking.studentIds()) {
        insertParticipant(connection, sessionId, studentId);
      }
      return load(connection, sessionId);
    });
  }

  @Override
  public Optional<Session> findById(int sessionId) {
    return transactions.inTransaction("find session " + sessionId,
        connection -> find(connection, SELECT_SESSION, sessionId));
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
      Session old = lockScheduled(connection, sessionId, "rescheduled");
      updateStatus(connection, sessionId, SessionStatus.RESCHEDULED);
      Slot newSlot = old.slot().movedTo(newStart);
      int newSessionId = insertSession(connection, newSlot, old.capacity(), sessionId);
      copyParticipants(connection, sessionId, newSessionId);
      return load(connection, newSessionId);
    });
  }

  @Override
  public Session markCompleted(int sessionId) {
    return changeScheduledStatus(sessionId, SessionStatus.COMPLETED, "completed");
  }

  @Override
  public Session cancel(int sessionId) {
    return changeScheduledStatus(sessionId, SessionStatus.CANCELLED, "cancelled");
  }

  @Override
  public Session recordAttendance(int sessionId, int studentId, Attendance attendance) {
    return transactions.inTransaction("record attendance for session " + sessionId,
        connection -> {
          try (PreparedStatement statement = connection.prepareStatement(UPDATE_ATTENDANCE)) {
            statement.setString(1, attendance.name());
            statement.setInt(2, sessionId);
            statement.setInt(3, studentId);
            if (statement.executeUpdate() == 0) {
              throw new RecordNotFoundException("Booking of student " + studentId + " in session",
                  sessionId);
            }
          }
          return load(connection, sessionId);
        });
  }

  @Override
  public void deleteBookingMadeInError(int sessionId) {
    transactions.inTransaction("remove session " + sessionId, connection -> {
      lockScheduled(connection, sessionId, "removed");
      refuseIfAttendanceRecorded(connection, sessionId);
      try (PreparedStatement statement = connection.prepareStatement(DELETE_BOOKING)) {
        statement.setInt(1, sessionId);
        statement.executeUpdate();
      }
      return null;
    });
  }

  private Session changeScheduledStatus(int sessionId, SessionStatus target, String verb) {
    return transactions.inTransaction("mark session " + sessionId + " " + verb, connection -> {
      lockScheduled(connection, sessionId, verb);
      updateStatus(connection, sessionId, target);
      return load(connection, sessionId);
    });
  }

  private static Session lockScheduled(Connection connection, int sessionId, String verb)
      throws SQLException {
    Session session = find(connection, SELECT_SESSION_FOR_UPDATE, sessionId)
        .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, sessionId));
    if (session.status() != SessionStatus.SCHEDULED) {
      throw new InvalidSessionChangeException("Session " + sessionId + " is "
          + session.status() + "; only a scheduled session can be " + verb);
    }
    return session;
  }

  private static void refuseIfAttendanceRecorded(Connection connection, int sessionId)
      throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(COUNT_RECORDED_ATTENDANCE)) {
      statement.setInt(1, sessionId);
      try (ResultSet rows = statement.executeQuery()) {
        rows.next();
        if (rows.getInt(1) > 0) {
          throw new InvalidSessionChangeException("Session " + sessionId
              + " has attendance recorded, so it is history and cannot be removed");
        }
      }
    }
  }

  private static int insertSession(Connection connection, Slot slot, int capacity,
      Integer rescheduledFromId) throws SQLException {
    try (PreparedStatement statement = connection.prepareStatement(INSERT_SESSION)) {
      statement.setInt(1, slot.tutorId());
      statement.setInt(2, slot.subjectId());
      statement.setObject(3, slot.startsAt());
      statement.setInt(4, slot.durationMinutes());
      statement.setInt(5, capacity);
      statement.setObject(6, rescheduledFromId, Types.INTEGER);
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
    return find(connection, SELECT_SESSION, sessionId)
        .orElseThrow(() -> new RecordNotFoundException(RECORD_TYPE, sessionId));
  }

  private static Optional<Session> find(Connection connection, String sql, int sessionId)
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
