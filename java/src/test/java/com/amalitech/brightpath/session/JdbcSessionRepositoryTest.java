package com.amalitech.brightpath.session;

import static com.amalitech.brightpath.RefusalAssertions.assertRefusedByDatabase;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.TestDatabase;
import com.amalitech.brightpath.error.InvalidSessionChangeException;
import com.amalitech.brightpath.error.MissingRateException;
import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import com.amalitech.brightpath.student.JdbcStudentRepository;
import com.amalitech.brightpath.student.NewStudent;
import com.amalitech.brightpath.student.Student;
import com.amalitech.brightpath.student.StudentName;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcSessionRepositoryTest {

  private static final int MR_ADJEI = 1;
  private static final int MATHS = 1;
  private static final int KOJO_MENSAH = 3;
  private static final int ADWOA_FRIMPONG = 6;
  private static final int FIIFI_TETTEH = 7;
  /** Mr Adjei, Maths, Adwoa Frimpong, 2025-02-25 13:00, completed. */
  private static final int SESSION_39 = 39;
  private static final int NO_SUCH_ID = 9999;
  private static final LocalDateTime CLASH_TIME = LocalDateTime.of(2025, 2, 25, 13, 0);
  private static final LocalDateTime NEXT_MONTH = LocalDateTime.of(2025, 3, 4, 16, 0);
  private static final String COUNT_SESSIONS = "SELECT count(*) FROM session";
  private static final String BOOK = "book a session";

  private SessionRepository sessions;

  @BeforeEach
  void resetDatabase() {
    TestDatabase.resetToSeedData();
    sessions = new JdbcSessionRepository(TestDatabase.createTransactions());
  }

  @Test
  void book_storesASessionAndItsStudent() {
    Session booked = bookKojoWithAdjeiNextMonth();

    assertEquals(booked, sessions.findById(booked.id()).orElseThrow());
    assertAll(
        () -> assertEquals(SessionStatus.SCHEDULED, booked.status()),
        () -> assertEquals(1, booked.capacity()),
        () -> assertEquals(List.of(createKojoUpdate(Attendance.BOOKED)),
            booked.participants()),
        () -> assertTrue(booked.replacedSession().isEmpty()));
  }

  @Test
  void book_refusesTheExportsDoubleBooking() {
    long before = TestDatabase.queryNumber(COUNT_SESSIONS);

    TutorDoubleBookedException refused = assertThrows(TutorDoubleBookedException.class,
        () -> sessions.book(Booking.createOneToOne(createAdjeiSlot(CLASH_TIME), KOJO_MENSAH)));

    assertRefusedByDatabase(refused, BOOK);
    assertEquals(before, TestDatabase.queryNumber(COUNT_SESSIONS));
  }

  @Test
  void book_refusesAPartialOverlap() {
    Booking overlapping =
        Booking.createOneToOne(createAdjeiSlot(CLASH_TIME.plusMinutes(30)), KOJO_MENSAH);

    TutorDoubleBookedException refused =
        assertThrows(TutorDoubleBookedException.class, () -> sessions.book(overlapping));

    assertRefusedByDatabase(refused, BOOK);
  }

  @Test
  void book_allowsABackToBackSession() {
    Session booked = sessions.book(Booking.createOneToOne(createAdjeiSlot(CLASH_TIME.plusHours(1)),
        KOJO_MENSAH));

    assertEquals(SessionStatus.SCHEDULED, booked.status());
  }

  @Test
  void book_refusesTwoStudentsInAOneToOneSessionAndStoresNothing() {
    long before = TestDatabase.queryNumber(COUNT_SESSIONS);
    Booking tooMany =
        new Booking(createAdjeiSlot(NEXT_MONTH), 1, List.of(KOJO_MENSAH, FIIFI_TETTEH));

    SessionFullException refused =
        assertThrows(SessionFullException.class, () -> sessions.book(tooMany));

    assertRefusedByDatabase(refused, BOOK);
    assertEquals(before, TestDatabase.queryNumber(COUNT_SESSIONS));
  }

  @Test
  void book_allowsAGroupSessionUpToItsCapacity() {
    Session group = sessions.book(
        new Booking(createAdjeiSlot(NEXT_MONTH), 2, List.of(KOJO_MENSAH, FIIFI_TETTEH)));

    assertEquals(2, group.participants().size());
  }

  @Test
  void book_refusesAStudentWithNoRateInForce() {
    Student newcomer = new JdbcStudentRepository(TestDatabase.createTransactions())
        .create(new NewStudent(new StudentName("No Rate Yet"), 1));
    Booking unpriced = Booking.createOneToOne(createAdjeiSlot(NEXT_MONTH), newcomer.id());

    MissingRateException refused =
        assertThrows(MissingRateException.class, () -> sessions.book(unpriced));

    assertRefusedByDatabase(refused, BOOK);
  }

  @Test
  void book_refusesAMissingBooking() {
    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> sessions.book(null));

    assertEquals("booking", refused.getMessage());
  }

  @Test
  void findById_isEmptyForAnUnknownId() {
    assertTrue(sessions.findById(NO_SUCH_ID).isEmpty());
  }

  @Test
  void reschedule_keepsTheOldSessionAndLinksTheNewOne() {
    Session booked = bookKojoWithAdjeiNextMonth();

    Session moved = sessions.reschedule(booked.id(), NEXT_MONTH.plusDays(1));

    assertAll(
        () -> assertEquals(booked.id(), moved.replacedSession().orElseThrow()),
        () -> assertEquals(NEXT_MONTH.plusDays(1), moved.slot().startsAt()),
        () -> assertEquals(booked.participants(), moved.participants()),
        () -> assertEquals(SessionStatus.RESCHEDULED,
            sessions.findById(booked.id()).orElseThrow().status()));
  }

  @Test
  void reschedule_intoAClashIsRefusedAndChangesNothing() {
    Session booked = bookKojoWithAdjeiNextMonth();

    TutorDoubleBookedException refused = assertThrows(TutorDoubleBookedException.class,
        () -> sessions.reschedule(booked.id(), CLASH_TIME));

    assertRefusedByDatabase(refused, "reschedule session " + booked.id());
    assertEquals(SessionStatus.SCHEDULED, sessions.findById(booked.id()).orElseThrow().status());
  }

  @Test
  void reschedule_refusesASessionThatAlreadyTookPlace() {
    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.reschedule(SESSION_39, NEXT_MONTH));

    assertEquals("Session 39 is COMPLETED; only a scheduled session can be rescheduled",
        refused.getMessage());
  }

  @Test
  void reschedule_refusesWhenEveryStudentHasCancelled() {
    Session booked = bookKojoWithAdjeiNextMonth();
    sessions.recordAttendance(booked.id(), createKojoUpdate(Attendance.CANCELLED));

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.reschedule(booked.id(), NEXT_MONTH.plusDays(1)));

    assertEquals("Session " + booked.id()
        + " has no students left who have not cancelled; cancel it instead", refused.getMessage());
  }

  @Test
  void reschedule_reportsAnUnknownSession() {
    RecordNotFoundException missing = assertThrows(RecordNotFoundException.class,
        () -> sessions.reschedule(NO_SUCH_ID, NEXT_MONTH));

    assertEquals("Session 9999 does not exist", missing.getMessage());
  }

  @Test
  void reschedule_isRecordedAgainstTheStaffMember() {
    Session booked = bookKojoWithAdjeiNextMonth();

    sessions.reschedule(booked.id(), NEXT_MONTH.plusDays(1));

    assertEquals(1, TestDatabase.queryNumber("""
        SELECT count(*) FROM change_record
        WHERE table_name = 'session' AND action = 'UPDATE'
          AND row_key ->> 'session_id' = ?::text
          AND new_values ->> 'status' = 'RESCHEDULED'
          AND changed_by = 'staff:' || ?::text""", booked.id(), TestDatabase.CENTRE_MANAGER));
  }

  @Test
  void markCompleted_recordsThatTheSessionTookPlace() {
    Session booked = bookKojoWithAdjeiNextMonth();

    assertEquals(SessionStatus.COMPLETED, sessions.markCompleted(booked.id()).status());
  }

  @Test
  void cancel_freesTheSlotForAnotherBooking() {
    Session booked = bookKojoWithAdjeiNextMonth();

    assertEquals(SessionStatus.CANCELLED, sessions.cancel(booked.id()).status());
    Session rebooked =
        sessions.book(Booking.createOneToOne(createAdjeiSlot(NEXT_MONTH), FIIFI_TETTEH));
    assertEquals(SessionStatus.SCHEDULED, rebooked.status());
  }

  @Test
  void cancel_refusesASessionThatAlreadyTookPlace() {
    InvalidSessionChangeException refused =
        assertThrows(InvalidSessionChangeException.class, () -> sessions.cancel(SESSION_39));

    assertEquals("Session 39 is COMPLETED; only a scheduled session can be cancelled",
        refused.getMessage());
  }

  @Test
  void recordAttendance_updatesThatStudentsBookingAfterTheSession() {
    Session booked = bookKojoWithAdjeiNextMonth();
    sessions.markCompleted(booked.id());

    Session updated = sessions.recordAttendance(booked.id(), createKojoUpdate(Attendance.NO_SHOW));

    assertEquals(List.of(createKojoUpdate(Attendance.NO_SHOW)),
        updated.participants());
  }

  @Test
  void recordAttendance_refusesAttendedBeforeTheSessionHappens() {
    Session booked = bookKojoWithAdjeiNextMonth();

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.recordAttendance(booked.id(), createKojoUpdate(Attendance.ATTENDED)));

    assertEquals("Session " + booked.id()
        + " is SCHEDULED, so attendance cannot be recorded as ATTENDED", refused.getMessage());
  }

  @Test
  void recordAttendance_refusesACancelledSession() {
    Session booked = bookKojoWithAdjeiNextMonth();
    sessions.cancel(booked.id());

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.recordAttendance(booked.id(), createKojoUpdate(Attendance.CANCELLED)));

    assertEquals("Session " + booked.id()
        + " is CANCELLED, so attendance cannot be recorded as CANCELLED", refused.getMessage());
  }

  @Test
  void recordAttendance_reportsAStudentWhoIsNotBooked() {
    RecordNotFoundException missing = assertThrows(RecordNotFoundException.class,
        () -> sessions.recordAttendance(SESSION_39, createKojoUpdate(Attendance.ATTENDED)));

    assertEquals("Booking of student 3 in session 39 does not exist", missing.getMessage());
  }

  @Test
  void deleteBookingMadeInError_removesTheSessionAndItsBookings() {
    Session booked = bookKojoWithAdjeiNextMonth();

    sessions.deleteBookingMadeInError(booked.id());

    assertTrue(sessions.findById(booked.id()).isEmpty());
    assertEquals(0, TestDatabase.queryNumber(
        "SELECT count(*) FROM session_participant WHERE session_id = ?", booked.id()));
  }

  @Test
  void deleteBookingMadeInError_refusesASessionThatTookPlace() {
    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.deleteBookingMadeInError(SESSION_39));

    assertEquals("Session 39 is COMPLETED; only a scheduled session can be removed",
        refused.getMessage());
  }

  @Test
  void deleteBookingMadeInError_refusesASessionWithAttendanceRecorded() {
    Session booked = bookKojoWithAdjeiNextMonth();
    sessions.recordAttendance(booked.id(), createKojoUpdate(Attendance.CANCELLED));

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.deleteBookingMadeInError(booked.id()));

    assertEquals("Session " + booked.id()
        + " has attendance recorded, so it is history and cannot be removed",
        refused.getMessage());
    assertTrue(sessions.findById(booked.id()).isPresent());
  }

  @Test
  void deleteBookingMadeInError_refusesASessionThatReplacedAnother() {
    Session booked = bookKojoWithAdjeiNextMonth();
    Session moved = sessions.reschedule(booked.id(), NEXT_MONTH.plusDays(1));

    InvalidSessionChangeException refused = assertThrows(InvalidSessionChangeException.class,
        () -> sessions.deleteBookingMadeInError(moved.id()));

    assertEquals("Session " + moved.id() + " replaced session " + booked.id()
        + "; removing it would break that history, so cancel it instead", refused.getMessage());
    assertTrue(sessions.findById(moved.id()).isPresent());
  }

  @Test
  void deleteBookingMadeInError_reportsAnUnknownSession() {
    RecordNotFoundException missing = assertThrows(RecordNotFoundException.class,
        () -> sessions.deleteBookingMadeInError(NO_SUCH_ID));

    assertEquals("Session 9999 does not exist", missing.getMessage());
  }

  @Test
  void seededSession39_isAdwoasCompletedMathsLesson() {
    Session session = sessions.findById(SESSION_39).orElseThrow();

    assertEquals(new Session(SESSION_39, createAdjeiSlot(CLASH_TIME), 1,
        SessionStatus.COMPLETED, null,
        List.of(new Participant(ADWOA_FRIMPONG, Attendance.ATTENDED))), session);
  }

  private Session bookKojoWithAdjeiNextMonth() {
    return sessions.book(Booking.createOneToOne(createAdjeiSlot(NEXT_MONTH), KOJO_MENSAH));
  }

  private static Participant createKojoUpdate(Attendance attendance) {
    return new Participant(KOJO_MENSAH, attendance);
  }

  private static Slot createAdjeiSlot(LocalDateTime startsAt) {
    return new Slot(MR_ADJEI, MATHS, startsAt, 60);
  }
}
