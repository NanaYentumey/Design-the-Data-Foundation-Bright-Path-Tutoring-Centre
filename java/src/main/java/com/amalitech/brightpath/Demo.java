package com.amalitech.brightpath;

import com.amalitech.brightpath.config.DatabaseSettings;
import com.amalitech.brightpath.error.DataAccessException;
import com.amalitech.brightpath.error.InvalidSessionChangeException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import com.amalitech.brightpath.jdbc.KnownErrorRules;
import com.amalitech.brightpath.jdbc.SqlErrorTranslator;
import com.amalitech.brightpath.jdbc.TransactionRunner;
import com.amalitech.brightpath.jdbc.Transactions;
import com.amalitech.brightpath.session.Attendance;
import com.amalitech.brightpath.session.Booking;
import com.amalitech.brightpath.session.JdbcSessionRepository;
import com.amalitech.brightpath.session.Participant;
import com.amalitech.brightpath.session.Session;
import com.amalitech.brightpath.session.SessionRepository;
import com.amalitech.brightpath.session.Slot;
import com.amalitech.brightpath.student.JdbcStudentRepository;
import com.amalitech.brightpath.student.Student;
import com.amalitech.brightpath.student.StudentDetails;
import com.amalitech.brightpath.student.StudentRepository;
import java.io.PrintStream;
import java.util.List;

/**
 * Walks through the data-access layer against the seeded database: full create, read, update and
 * delete for students and sessions, and the database refusing a double booking.
 *
 * <p>The demo can be run again and again: its students are removed, and its sessions end up
 * cancelled, rescheduled or removed, which frees the tutor's time. Each run still adds two
 * sessions to the history (one rescheduled, one cancelled) and its changes to the audit trail.
 */
public final class Demo {

  /** The centre manager, the only staff member the seed creates. */
  private static final int CENTRE_MANAGER = 1;
  /** Session 39: Mr Adjei, Maths, 2025-02-25 13:00, the booking that clashed with session 40. */
  private static final int CLASHING_SESSION = 39;
  private static final int ONE_HOUR = 60;
  private static final int GROUP_OF_TWO = 2;
  /** Days after session 39 to place the demo's group session, clear of the one-to-one ones. */
  private static final int GROUP_DAY = 10;

  private final StudentRepository students;
  private final SessionRepository sessions;
  private final PrintStream out;

  /**
   * Creates the demo.
   *
   * @param students where students are stored
   * @param sessions where sessions are stored
   * @param out where the walkthrough is printed
   */
  public Demo(StudentRepository students, SessionRepository sessions, PrintStream out) {
    this.students = students;
    this.sessions = sessions;
    this.out = out;
  }

  /**
   * Runs the demo. Needs the database variables described in the README.
   *
   * @param args not used
   */
  public static void main(String[] args) {
    DatabaseSettings settings = DatabaseSettings.readFromEnvironment(System.getenv());
    Transactions transactions = new TransactionRunner(settings.createDataSource(),
        () -> CENTRE_MANAGER, new SqlErrorTranslator(KnownErrorRules.ALL));
    new Demo(new JdbcStudentRepository(transactions), new JdbcSessionRepository(transactions),
        System.out).runWalkthrough();
  }

  /** Runs the whole walkthrough. */
  public void runWalkthrough() {
    showStudents();
    showSessions();
  }

  private void showStudents() {
    printHeading("Students: create, read, update, delete");
    List<Student> everyone = students.findAll();
    printLine("There are %d students; the first is %s", everyone.size(), everyone.getFirst());

    int guardianId = everyone.getFirst().guardianId();
    Student created = students.create(new StudentDetails("Aoife O'Brien", guardianId));
    printLine("Created %s (the quote in the name is safe: it is a parameter)", created);
    printLine("Read it back: %s", students.findById(created.id()).orElseThrow());
    printLine("Updated: %s",
        students.update(created.id(), new StudentDetails("Aoife O'Brien-Mensah", guardianId)));
    students.delete(created.id());
    printLine("Deleted; finding it again gives %s", students.findById(created.id()));

    Student withHistory = everyone.getFirst();
    showExpectedRefusal("Delete " + withHistory.fullName() + ", who has sessions",
        ReferentialIntegrityException.class, () -> students.delete(withHistory.id()));
  }

  private void showSessions() {
    printHeading("Sessions: the rule, create, read, update, delete");
    Session existing = sessions.findById(CLASHING_SESSION).orElseThrow();
    printLine("Session 39: %s", existing);
    int studentId = existing.participants().getFirst().studentId();
    int otherStudentId = students.findAll().getLast().id();
    showTheRule(existing.slot(), studentId, otherStudentId);
    showOneToOneLifecycle(createSlotNextWeek(existing.slot()), studentId);
    showGroupBookingMadeInError(existing.slot(), studentId, otherStudentId);
  }

  private void showTheRule(Slot takenSlot, int studentId, int otherStudentId) {
    showExpectedRefusal(
        "Book the same tutor for another student at the same time (export session 40)",
        TutorDoubleBookedException.class,
        () -> sessions.book(Booking.createOneToOne(takenSlot, otherStudentId)));
    showExpectedRefusal("Put two students into a one-to-one session", SessionFullException.class,
        () -> sessions.book(new Booking(createSlotNextWeek(takenSlot), 1,
            List.of(studentId, otherStudentId))));
  }

  private void showOneToOneLifecycle(Slot freeSlot, int studentId) {
    Session booked = sessions.book(Booking.createOneToOne(freeSlot, studentId));
    printLine("Booked: %s", booked);
    Session moved = sessions.reschedule(booked.id(), booked.slot().startsAt().plusDays(1));
    printLine("Rescheduled to a new session %d, which replaces %s", moved.id(),
        moved.replacedSession().orElseThrow());
    printLine("The old one is now %s", sessions.findById(booked.id()).orElseThrow().status());
    Participant cancelled = new Participant(studentId, Attendance.CANCELLED);
    printLine("Attendance recorded: %s",
        sessions.recordAttendance(moved.id(), cancelled).participants());
    printLine("Cancelled: %s", sessions.cancel(moved.id()).status());
  }

  private void showGroupBookingMadeInError(Slot takenSlot, int studentId, int otherStudentId) {
    Slot groupSlot = takenSlot.copyWithStart(takenSlot.startsAt().plusDays(GROUP_DAY));
    Session group = sessions.book(
        new Booking(groupSlot, GROUP_OF_TWO, List.of(studentId, otherStudentId)));
    printLine("Booked a group session for two: %s", group.participants());
    sessions.deleteBookingMadeInError(group.id());
    printLine("Removed it as booked in error; finding it again gives %s",
        sessions.findById(group.id()));
    showExpectedRefusal("Remove session 39, which already took place",
        InvalidSessionChangeException.class,
        () -> sessions.deleteBookingMadeInError(CLASHING_SESSION));
  }

  private static Slot createSlotNextWeek(Slot slot) {
    return new Slot(slot.tutorId(), slot.subjectId(), slot.startsAt().plusWeeks(1), ONE_HOUR);
  }

  /**
   * Runs an action the database should refuse with exactly this exception. Any other failure,
   * such as a lost connection, is not an expected refusal and travels up unchanged.
   */
  private void showExpectedRefusal(String description,
      Class<? extends DataAccessException> expected, Runnable action) {
    try {
      action.run();
      printLine("UNEXPECTED: \"%s\" was allowed", description);
    } catch (DataAccessException refusal) {
      if (!expected.isInstance(refusal)) {
        throw refusal;
      }
      printLine("Refused as expected: %s%n    -> %s: %s", description,
          refusal.getClass().getSimpleName(), extractFirstLine(refusal.getMessage()));
    }
  }

  private static String extractFirstLine(String message) {
    return message.lines().findFirst().orElse(message);
  }

  private void printHeading(String title) {
    out.printf("%n== %s ==%n", title);
  }

  private void printLine(String format, Object... values) {
    out.printf(format + "%n", values);
  }
}
