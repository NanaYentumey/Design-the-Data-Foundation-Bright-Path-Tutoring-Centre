package com.amalitech.brightpath.session;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.error.InvalidSessionChangeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SessionTest {

  private static final Slot SLOT = new Slot(1, 1, LocalDateTime.of(2025, 3, 4, 16, 0), 60);
  private static final int SESSION = 2;
  private static final int STUDENT = 7;
  private static final int OTHER_STUDENT = 8;
  private static final int REPLACED_SESSION = 1;

  @Test
  void replacedSession_isTheSessionItReplaced() {
    assertEquals(REPLACED_SESSION, createSession(SessionStatus.SCHEDULED, REPLACED_SESSION,
        Attendance.BOOKED).replacedSession().orElseThrow());
  }

  @Test
  void replacedSession_isEmptyForAnOriginalBooking() {
    assertTrue(createScheduledSession(Attendance.BOOKED).replacedSession().isEmpty());
  }

  @ParameterizedTest
  @EnumSource(value = SessionStatus.class, names = "SCHEDULED", mode = EnumSource.Mode.EXCLUDE)
  void checkCanMoveTo_refusesAnySessionThatIsNotScheduled(SessionStatus status) {
    Session session = createSession(status, null, Attendance.BOOKED);

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanMoveTo(SessionStatus.CANCELLED));

    assertEquals("Session 2 is " + status + "; only a scheduled session can be cancelled",
        refused.getMessage());
  }

  @Test
  void checkCanMoveTo_allowsAScheduledSession() {
    Session session = createScheduledSession(Attendance.BOOKED);

    assertDoesNotThrow(() -> session.checkCanMoveTo(SessionStatus.CANCELLED));
  }

  @Test
  void checkCanMoveTo_refusesAMissingTarget() {
    Session session = createScheduledSession(Attendance.BOOKED);

    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> session.checkCanMoveTo(null));

    assertEquals("target", refused.getMessage());
  }

  @Test
  void formatForSentence_returnsTheLowerCaseName() {
    assertEquals("cancelled", SessionStatus.CANCELLED.formatForSentence());
  }

  @Test
  void checkCanBeRescheduled_refusesWhenEveryStudentHasCancelled() {
    Session session = createScheduledSession(Attendance.CANCELLED);

    InvalidSessionChangeException refused =
        assertThrows(InvalidSessionChangeException.class, session::checkCanBeRescheduled);

    assertEquals("Session 2 has no students left who have not cancelled; cancel it instead",
        refused.getMessage());
  }

  @Test
  void checkCanBeRescheduled_allowsWhenAStudentIsStillBooked() {
    Session session = new Session(SESSION, SLOT, 2, SessionStatus.SCHEDULED, null, List.of(
        new Participant(STUDENT, Attendance.CANCELLED),
        new Participant(OTHER_STUDENT, Attendance.BOOKED)));

    assertDoesNotThrow(session::checkCanBeRescheduled);
  }

  @Test
  void checkCanBeRemoved_allowsAnUntouchedOriginalBooking() {
    assertDoesNotThrow(() -> createScheduledSession(Attendance.BOOKED).checkCanBeRemoved());
  }

  @Test
  void checkCanBeRemoved_refusesASessionThatReplacedAnother() {
    Session session = createSession(SessionStatus.SCHEDULED, REPLACED_SESSION, Attendance.BOOKED);

    InvalidSessionChangeException refused =
        assertThrows(InvalidSessionChangeException.class, session::checkCanBeRemoved);

    assertEquals("Session 2 replaced session 1; removing it would break that history, so cancel"
        + " it instead", refused.getMessage());
  }

  @Test
  void checkCanBeRemoved_refusesASessionWithAttendanceRecorded() {
    Session session = createScheduledSession(Attendance.CANCELLED);

    InvalidSessionChangeException refused =
        assertThrows(InvalidSessionChangeException.class, session::checkCanBeRemoved);

    assertEquals("Session 2 has attendance recorded, so it is history and cannot be removed",
        refused.getMessage());
  }

  /** The only thing stopping this removal is that the session is no longer scheduled. */
  @Test
  void checkCanBeRemoved_refusesASessionThatIsNoLongerScheduled() {
    Session cancelledByTheCentre =
        createSession(SessionStatus.CANCELLED, null, Attendance.BOOKED);

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        cancelledByTheCentre::checkCanBeRemoved);

    assertEquals("Session 2 is CANCELLED; only a scheduled session can be removed",
        refused.getMessage());
  }

  @ParameterizedTest
  @EnumSource(value = Attendance.class, names = {"BOOKED", "CANCELLED"})
  void checkCanRecord_beforeTheSessionAllowsBookedOrCancelled(Attendance attendance) {
    assertDoesNotThrow(() -> createScheduledSession(Attendance.BOOKED).checkCanRecord(attendance));
  }

  @ParameterizedTest
  @EnumSource(value = Attendance.class, names = {"ATTENDED", "NO_SHOW"})
  void checkCanRecord_beforeTheSessionRefusesWhatCannotHaveHappened(Attendance attendance) {
    Session session = createScheduledSession(Attendance.BOOKED);

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanRecord(attendance));

    assertEquals("Session 2 is SCHEDULED, so attendance cannot be recorded as " + attendance,
        refused.getMessage());
  }

  @ParameterizedTest
  @EnumSource(value = Attendance.class, names = {"ATTENDED", "NO_SHOW", "CANCELLED"})
  void checkCanRecord_afterTheSessionAllowsWhatHappened(Attendance attendance) {
    Session session = createSession(SessionStatus.COMPLETED, null, Attendance.BOOKED);

    assertDoesNotThrow(() -> session.checkCanRecord(attendance));
  }

  @Test
  void checkCanRecord_afterTheSessionRefusesBooked() {
    Session session = createSession(SessionStatus.COMPLETED, null, Attendance.ATTENDED);

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanRecord(Attendance.BOOKED));

    assertEquals("Session 2 is COMPLETED, so attendance cannot be recorded as BOOKED",
        refused.getMessage());
  }

  @ParameterizedTest
  @EnumSource(value = SessionStatus.class, names = {"CANCELLED", "RESCHEDULED"})
  void checkCanRecord_refusesEverythingForASessionThatDidNotGoAhead(SessionStatus status) {
    Session session = createSession(status, null, Attendance.BOOKED);

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanRecord(Attendance.ATTENDED));

    assertEquals("Session 2 is " + status + ", so attendance cannot be recorded as ATTENDED",
        refused.getMessage());
  }

  @Test
  void checkCanRecord_refusesAMissingAttendance() {
    Session session = createScheduledSession(Attendance.BOOKED);

    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> session.checkCanRecord(null));

    assertEquals("attendance", refused.getMessage());
  }

  @Test
  void session_refusesAMissingSlot() {
    NullPointerException refused = assertThrows(NullPointerException.class,
        () -> new Session(SESSION, null, 1, SessionStatus.SCHEDULED, null, List.of()));

    assertEquals("slot", refused.getMessage());
  }

  @Test
  void participant_refusesAMissingAttendance() {
    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> new Participant(STUDENT, null));

    assertEquals("attendance", refused.getMessage());
  }

  @Test
  void participants_areTheSessionsOwnCopy() {
    List<Participant> participants = new ArrayList<>(
        List.of(new Participant(STUDENT, Attendance.BOOKED)));
    Session session = new Session(SESSION, SLOT, 1, SessionStatus.SCHEDULED, null, participants);

    participants.clear();

    assertEquals(1, session.participants().size());
  }

  private static Session createScheduledSession(Attendance attendance) {
    return createSession(SessionStatus.SCHEDULED, null, attendance);
  }

  private static Session createSession(SessionStatus status, Integer replaced,
      Attendance attendance) {
    return new Session(SESSION, SLOT, 1, status, replaced,
        List.of(new Participant(STUDENT, attendance)));
  }
}
