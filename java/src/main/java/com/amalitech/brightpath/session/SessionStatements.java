package com.amalitech.brightpath.session;

import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.jdbc.RowMapper;
import com.amalitech.brightpath.jdbc.Sql;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The SQL for one transaction's work on sessions, and how its rows become {@link Session}s. The
 * SQL is assembled only from the fixed constants below; every value comes in through a
 * {@code ?} placeholder, never by joining it into the text.
 */
final class SessionStatements {

  private static final String RECORD_TYPE = "Session";
  private static final String SESSION_COLUMNS = "session_id, tutor_id, subject_id, starts_at, "
      + "duration_min, capacity, status, rescheduled_from_id";
  private static final String SELECT_SESSION =
      "SELECT " + SESSION_COLUMNS + " FROM session WHERE session_id = ?";
  private static final String SELECT_SESSION_FOR_UPDATE = SELECT_SESSION + " FOR UPDATE";
  private static final String INSERT_SESSION = """
      INSERT INTO session (tutor_id, subject_id, starts_at, duration_min, capacity,
                           rescheduled_from_id)
      VALUES (?, ?, ?, ?, ?, ?)
      RETURNING session_id""";
  private static final String INSERT_PARTICIPANT =
      "INSERT INTO session_participant (session_id, student_id) VALUES (?, ?)";
  private static final String COPY_ACTIVE_PARTICIPANTS = """
      INSERT INTO session_participant (session_id, student_id)
      SELECT ?, student_id
      FROM session_participant
      WHERE session_id = ? AND attendance <> 'CANCELLED'""";
  private static final String SELECT_PARTICIPANTS = """
      SELECT student_id, attendance
      FROM session_participant
      WHERE session_id = ?
      ORDER BY student_id""";
  private static final String UPDATE_STATUS =
      "UPDATE session SET status = ? WHERE session_id = ?";
  private static final String UPDATE_ATTENDANCE =
      "UPDATE session_participant SET attendance = ? WHERE session_id = ? AND student_id = ?";
  private static final String DELETE_SESSION = "DELETE FROM session WHERE session_id = ?";

  private static final RowMapper<Integer> TO_SESSION_ID = row -> row.getInt("session_id");
  private static final RowMapper<Participant> TO_PARTICIPANT = row -> new Participant(
      row.getInt("student_id"), Attendance.valueOf(row.getString("attendance")));
  private static final RowMapper<SessionRow> TO_SESSION_ROW = row -> new SessionRow(
      row.getInt("session_id"),
      new Slot(row.getInt("tutor_id"), row.getInt("subject_id"),
          row.getObject("starts_at", LocalDateTime.class), row.getInt("duration_min")),
      row.getInt("capacity"),
      SessionStatus.valueOf(row.getString("status")),
      row.getObject("rescheduled_from_id", Integer.class));

  private final Sql sql;

  SessionStatements(Sql sql) {
    this.sql = Objects.requireNonNull(sql, "sql");
  }

  /** Inserts a session row and returns its new id. */
  int insertSession(NewSession session) throws SQLException {
    Slot slot = session.slot();
    return sql.queryOneRow(INSERT_SESSION, TO_SESSION_ID, slot.tutorId(), slot.subjectId(),
            slot.startsAt(), slot.durationMinutes(), session.capacity(),
            session.replacesSessionId())
        .orElseThrow(() -> new IllegalStateException("INSERT returned no session id"));
  }

  void addParticipant(int sessionId, int studentId) throws SQLException {
    sql.changeRows(INSERT_PARTICIPANT, sessionId, studentId);
  }

  /** Books every student of one session who has not cancelled into another. */
  void copyActiveParticipants(int fromSessionId, int toSessionId) throws SQLException {
    sql.changeRows(COPY_ACTIVE_PARTICIPANTS, toSessionId, fromSessionId);
  }

  void setStatus(int sessionId, SessionStatus status) throws SQLException {
    sql.changeRows(UPDATE_STATUS, status.name(), sessionId);
  }

  /** Records one student's attendance; the student must be booked into the session. */
  void setAttendance(int sessionId, Participant participant) throws SQLException {
    int changed = sql.changeRows(UPDATE_ATTENDANCE, participant.attendance().name(), sessionId,
        participant.studentId());
    if (changed == 0) {
      throw new RecordNotFoundException(
          "Booking of student " + participant.studentId() + " in session", sessionId);
    }
  }

  void deleteSession(int sessionId) throws SQLException {
    sql.changeRows(DELETE_SESSION, sessionId);
  }

  Optional<Session> findSession(int sessionId) throws SQLException {
    return readSession(SELECT_SESSION, sessionId);
  }

  /** Returns the session, which must exist. */
  Session loadSession(int sessionId) throws SQLException {
    return findSession(sessionId).orElseThrow(() -> createNotFoundError(sessionId));
  }

  /** Returns the session and locks its row until the transaction ends. */
  Session loadAndLock(int sessionId) throws SQLException {
    return readSession(SELECT_SESSION_FOR_UPDATE, sessionId)
        .orElseThrow(() -> createNotFoundError(sessionId));
  }

  private Optional<Session> readSession(String query, int sessionId) throws SQLException {
    Optional<SessionRow> row = sql.queryOneRow(query, TO_SESSION_ROW, sessionId);
    if (row.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(row.get().attachParticipants(
        sql.queryAllRows(SELECT_PARTICIPANTS, TO_PARTICIPANT, sessionId)));
  }

  private RecordNotFoundException createNotFoundError(int sessionId) {
    return new RecordNotFoundException(RECORD_TYPE, sessionId);
  }

  /** A session row before its students are attached. */
  private record SessionRow(int id, Slot slot, int capacity, SessionStatus status,
      Integer rescheduledFromId) {

    Session attachParticipants(List<Participant> participants) {
      return new Session(id, slot, capacity, status, rescheduledFromId, participants);
    }
  }
}
