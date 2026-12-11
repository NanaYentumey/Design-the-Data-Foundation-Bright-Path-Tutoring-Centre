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
import java.util.List;
import java.util.Objects;

/**
 * Shows the double-booking rule being enforced, then a session's whole life: booked,
 * rescheduled, attendance recorded and cancelled, plus a group booking removed as made in error.
 * It re-enacts the export's double booking with the seeded students and session involved.
 */
public final class SessionWalkthrough {

  /** Session 39: Mr Adjei, Maths, 2025-02-25 13:00, the booking that clashed with session 40. */
  private static final int CLASHING_SESSION = 39;
  /** Adwoa Frimpong, whom session 39 books (student ids follow the seed's insert order). */
  private static final int ADWOA_FRIMPONG = 6;
  /** Kojo Mensah, whom the export's session 40 tried to book in the same slot. */
  private static final int KOJO_MENSAH = 3;
  private static final int GROUP_OF_TWO = 2;
  /** Days after session 39 to place the group session, clear of the one-to-one ones. */
  private static final int GROUP_DAY = 10;

  private final SessionRepository sessions;
  private final ConsoleReport report;

  /**
   * Creates the walkthrough.
   *
   * @param sessions where sessions are stored
   * @param report where the walkthrough is printed
   */
  public SessionWalkthrough(SessionRepository sessions, ConsoleReport report) {
    this.sessions = Objects.requireNonNull(sessions, "sessions");
    this.report = Objects.requireNonNull(report, "report");
  }

  /**
   * Runs the session section. Its sessions end cancelled, rescheduled or removed, which frees the
   * tutor's time, so it can be run again.
   */
  public void runWalkthrough() {
    report.printHeading("Sessions: the rule, create, read, update, delete");
    Session existing = sessions.findById(CLASHING_SESSION).orElseThrow();
    report.printLine("Session 39: %s", existing);
    Slot takenSlot = existing.slot();
    showTheRule(takenSlot);
    showOneToOneLifecycle(createSlotOneWeekAfter(takenSlot));
    showGroupBookingMadeInError(takenSlot);
  }

  private void showTheRule(Slot takenSlot) {
    report.showExpectedRefusal(
        "Book the same tutor for Kojo at the same time (export session 40)",
        TutorDoubleBookedException.class,
        () -> sessions.book(Booking.createOneToOne(takenSlot, KOJO_MENSAH)));
    Booking twoInOneToOne = new Booking(createSlotOneWeekAfter(takenSlot), 1,
        List.of(ADWOA_FRIMPONG, KOJO_MENSAH));
    report.showExpectedRefusal("Put two students into a one-to-one session",
        SessionFullException.class, () -> sessions.book(twoInOneToOne));
  }

  private void showOneToOneLifecycle(Slot freeSlot) {
    Session moved = showBookingThenReschedule(freeSlot);
    showAttendanceThenCancellation(moved);
  }

  private Session showBookingThenReschedule(Slot freeSlot) {
    Session booked = sessions.book(Booking.createOneToOne(freeSlot, ADWOA_FRIMPONG));
    report.printLine("Booked: %s", booked);
    Session moved = sessions.reschedule(booked.id(), freeSlot.startsAt().plusDays(1));
    report.printLine("Rescheduled to a new session %d, which replaces %s", moved.id(),
        moved.replacedSession().orElseThrow());
    Session original = sessions.findById(booked.id()).orElseThrow();
    report.printLine("The old one is now %s", original.status());
    return moved;
  }

  private void showAttendanceThenCancellation(Session session) {
    Participant cancelled = new Participant(ADWOA_FRIMPONG, Attendance.CANCELLED);
    report.printLine("Attendance recorded: %s",
        sessions.recordAttendance(session.id(), cancelled).participants());
    report.printLine("Cancelled: %s", sessions.cancel(session.id()).status());
  }

  private void showGroupBookingMadeInError(Slot takenSlot) {
    Slot groupSlot = takenSlot.copyWithStart(takenSlot.startsAt().plusDays(GROUP_DAY));
    Session group = sessions.book(
        new Booking(groupSlot, GROUP_OF_TWO, List.of(ADWOA_FRIMPONG, KOJO_MENSAH)));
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
