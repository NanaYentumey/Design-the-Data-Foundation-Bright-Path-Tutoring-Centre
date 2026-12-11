package com.amalitech.brightpath.demo;

import com.amalitech.brightpath.error.InvalidSessionChangeException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import com.amalitech.brightpath.session.Attendance;
import com.amalitech.brightpath.session.Booking;
import com.amalitech.brightpath.session.Participant;
import com.amalitech.brightpath.session.Session;
import com.amalitech.brightpath.session.SessionRepository;
import com.amalitech.brightpath.session.Slot;
import com.amalitech.brightpath.student.StudentRepository;
import java.util.List;

/**
 * Shows the double-booking rule being enforced, then a session's whole life: booked,
 * rescheduled, attendance recorded and cancelled, plus a group booking removed as made in error.
 */
public final class SessionWalkthrough {

  /** Session 39: Mr Adjei, Maths, 2025-02-25 13:00, the booking that clashed with session 40. */
  private static final int CLASHING_SESSION = 39;
  private static final int GROUP_OF_TWO = 2;
  /** Days after session 39 to place the group session, clear of the one-to-one ones. */
  private static final int GROUP_DAY = 10;

  private final SessionRepository sessions;
  private final StudentRepository students;
  private final ConsoleReport report;

  /**
   * Creates the walkthrough.
   *
   * @param sessions where sessions are stored
   * @param students where students are stored, to pick a second student
   * @param report where the walkthrough is printed
   */
  public SessionWalkthrough(SessionRepository sessions, StudentRepository students,
      ConsoleReport report) {
    this.sessions = sessions;
    this.students = students;
    this.report = report;
  }

  /**
   * Runs the session section. Its sessions end cancelled, rescheduled or removed, which frees the
   * tutor's time, so it can be run again.
   */
  public void runWalkthrough() {
    report.printHeading("Sessions: the rule, create, read, update, delete");
    Session existing = sessions.findById(CLASHING_SESSION).orElseThrow();
    report.printLine("Session 39: %s", existing);
    int studentId = existing.participants().getFirst().studentId();
    int otherStudentId = students.findAll().getLast().id();
    showTheRule(existing.slot(), studentId, otherStudentId);
    showOneToOneLifecycle(createSlotOneWeekAfter(existing.slot()), studentId);
    showGroupBookingMadeInError(existing.slot(), studentId, otherStudentId);
  }

  private void showTheRule(Slot takenSlot, int studentId, int otherStudentId) {
    report.showExpectedRefusal(
        "Book the same tutor for another student at the same time (export session 40)",
        TutorDoubleBookedException.class,
        () -> sessions.book(Booking.createOneToOne(takenSlot, otherStudentId)));
    Booking twoInOneToOne = new Booking(createSlotOneWeekAfter(takenSlot), 1,
        List.of(studentId, otherStudentId));
    report.showExpectedRefusal("Put two students into a one-to-one session",
        SessionFullException.class, () -> sessions.book(twoInOneToOne));
  }

  private void showOneToOneLifecycle(Slot freeSlot, int studentId) {
    Session moved = showBookingThenReschedule(freeSlot, studentId);
    showAttendanceThenCancellation(moved, studentId);
  }

  private Session showBookingThenReschedule(Slot freeSlot, int studentId) {
    Session booked = sessions.book(Booking.createOneToOne(freeSlot, studentId));
    report.printLine("Booked: %s", booked);
    Session moved = sessions.reschedule(booked.id(), booked.slot().startsAt().plusDays(1));
    report.printLine("Rescheduled to a new session %d, which replaces %s", moved.id(),
        moved.replacedSession().orElseThrow());
    report.printLine("The old one is now %s",
        sessions.findById(booked.id()).orElseThrow().status());
    return moved;
  }

  private void showAttendanceThenCancellation(Session session, int studentId) {
    Participant cancelled = new Participant(studentId, Attendance.CANCELLED);
    report.printLine("Attendance recorded: %s",
        sessions.recordAttendance(session.id(), cancelled).participants());
    report.printLine("Cancelled: %s", sessions.cancel(session.id()).status());
  }

  private void showGroupBookingMadeInError(Slot takenSlot, int studentId, int otherStudentId) {
    Slot groupSlot = takenSlot.copyWithStart(takenSlot.startsAt().plusDays(GROUP_DAY));
    Session group = sessions.book(
        new Booking(groupSlot, GROUP_OF_TWO, List.of(studentId, otherStudentId)));
    report.printLine("Booked a group session for two: %s", group.participants());
    sessions.deleteBookingMadeInError(group.id());
    report.printLine("Removed it as booked in error; finding it again gives %s",
        sessions.findById(group.id()));
    report.showExpectedRefusal("Remove session 39, which already took place",
        InvalidSessionChangeException.class,
        () -> sessions.deleteBookingMadeInError(CLASHING_SESSION));
  }

  private Slot createSlotOneWeekAfter(Slot slot) {
    return slot.copyWithStart(slot.startsAt().plusWeeks(1));
  }
}
