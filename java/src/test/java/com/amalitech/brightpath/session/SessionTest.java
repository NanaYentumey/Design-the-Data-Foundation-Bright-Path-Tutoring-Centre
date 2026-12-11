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

    assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanMoveTo(SessionStatus.CANCELLED));
  }

  @Test
  void checkCanMoveTo_allowsAScheduledSession() {
    Session session = createScheduledSession(Attendance.BOOKED);

    assertDoesNotThrow(() -> session.checkCanMoveTo(SessionStatus.CANCELLED));
  }

  @Test
  void formatForSentence_returnsTheLowerCaseName() {
    assertEquals("cancelled", SessionStatus.CANCELLED.formatForSentence());
  }

  @Test
  void checkCanBeRescheduled_refusesWhenEveryStudentHasCancelled() {
    Session session = createScheduledSession(Attendance.CANCELLED);

    assertThrows(InvalidSessionChangeException.class, session::checkCanBeRescheduled);
  }

  @Test
  void checkCanBeRescheduled_allowsWhenAStudentIsStillBooked() {
    Session session = new Session(1, SLOT, 2, SessionStatus.SCHEDULED, null, List.of(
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

    assertThrows(InvalidSessionChangeException.class, session::checkCanBeRemoved);
  }

  @Test
  void checkCanBeRemoved_refusesASessionWithAttendanceRecorded() {
    Session session = createScheduledSession(Attendance.CANCELLED);

    assertThrows(InvalidSessionChangeException.class, session::checkCanBeRemoved);
  }

  /** The only thing stopping this removal is that the session is no longer scheduled. */
  @Test
  void checkCanBeRemoved_refusesASessionThatIsNoLongerScheduled() {
    Session cancelledByTheCentre =
        createSession(SessionStatus.CANCELLED, null, Attendance.BOOKED);

    assertThrows(InvalidSessionChangeException.class, cancelledByTheCentre::checkCanBeRemoved);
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

    assertThrows(InvalidSessionChangeException.class, () -> session.checkCanRecord(attendance));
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

    assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanRecord(Attendance.BOOKED));
  }

  @ParameterizedTest
  @EnumSource(value = SessionStatus.class, names = {"CANCELLED", "RESCHEDULED"})
  void checkCanRecord_refusesEverythingForASessionThatDidNotGoAhead(SessionStatus status) {
    Session session = createSession(status, null, Attendance.BOOKED);

    assertThrows(InvalidSessionChangeException.class,
        () -> session.checkCanRecord(Attendance.ATTENDED));
  }

  @Test
  void participants_areTheSessionsOwnCopy() {
    List<Participant> participants = new ArrayList<>(
        List.of(new Participant(STUDENT, Attendance.BOOKED)));
    Session session = new Session(1, SLOT, 1, SessionStatus.SCHEDULED, null, participants);

    participants.clear();

    assertEquals(1, session.participants().size());
  }

  private static Session createScheduledSession(Attendance attendance) {
    return createSession(SessionStatus.SCHEDULED, null, attendance);
  }

  private static Session createSession(SessionStatus status, Integer replaced,
      Attendance attendance) {
    return new Session(2, SLOT, 1, status, replaced,
        List.of(new Participant(STUDENT, attendance)));
  }
}
