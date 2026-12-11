package com.amalitech.brightpath;

import com.amalitech.brightpath.config.DatabaseSettings;
import com.amalitech.brightpath.config.MissingSettingException;
import com.amalitech.brightpath.demo.ConsoleReport;
import com.amalitech.brightpath.demo.SessionWalkthrough;
import com.amalitech.brightpath.demo.StudentWalkthrough;
import com.amalitech.brightpath.error.BrightPathException;
import com.amalitech.brightpath.jdbc.KnownErrorRules;
import com.amalitech.brightpath.jdbc.SqlErrorTranslator;
import com.amalitech.brightpath.jdbc.TransactionRunner;
import com.amalitech.brightpath.jdbc.Transactions;
import com.amalitech.brightpath.session.JdbcSessionRepository;
import com.amalitech.brightpath.session.SessionRepository;
import com.amalitech.brightpath.student.JdbcStudentRepository;
import com.amalitech.brightpath.student.StudentRepository;
import java.io.PrintStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;

/**
 * Walks through the data-access layer against the seeded database: full create, read, update and
 * delete for students and sessions, and the database refusing a double booking. This class only
 * wires the pieces together; each section of the walkthrough is its own class.
 *
 * <p>The demo can be run again and again: its students are removed, and its sessions end up
 * cancelled, rescheduled or removed, which frees the tutor's time. Each run still adds two
 * sessions to the history (one rescheduled, one cancelled) and its changes to the audit trail.
 */
public final class Demo {

  /** The centre manager, the only staff member the seed creates. */
  private static final int CENTRE_MANAGER = 1;
  /** The exit status when the demo cannot run or finish. */
  private static final int EXIT_FAILED = 1;
  private static final Logger logger = System.getLogger(Demo.class.getName());

  private final StudentWalkthrough studentWalkthrough;
  private final SessionWalkthrough sessionWalkthrough;

  /**
   * Creates the demo from its two sections.
   *
   * @param studentWalkthrough the student section
   * @param sessionWalkthrough the session section
   */
  public Demo(StudentWalkthrough studentWalkthrough, SessionWalkthrough sessionWalkthrough) {
    this.studentWalkthrough = Objects.requireNonNull(studentWalkthrough, "studentWalkthrough");
    this.sessionWalkthrough = Objects.requireNonNull(sessionWalkthrough, "sessionWalkthrough");
  }

  /**
   * Runs the demo. Needs the database variables described in the README.
   *
   * <p>This is the program's one logging boundary: a missing setting or an unexpected database
   * failure is logged here once, with its cause, and the program exits with status 1. Everything
   * below it throws instead of logging.
   *
   * @param args not used
   */
  public static void main(String[] args) {
    try {
      DatabaseSettings settings = DatabaseSettings.readFromEnvironment(System.getenv());
      Transactions transactions = new TransactionRunner(settings.createDataSource(),
          () -> CENTRE_MANAGER, new SqlErrorTranslator(KnownErrorRules.ALL));
      createDemo(new JdbcStudentRepository(transactions), new JdbcSessionRepository(transactions),
          System.out).runWalkthrough();
    } catch (MissingSettingException | BrightPathException failure) {
      logger.log(Level.ERROR, "The demo stopped: " + failure.getMessage(), failure);
      System.exit(EXIT_FAILED);
    }
  }

  /**
   * Wires a demo that prints to the given stream.
   *
   * @param students where students are stored
   * @param sessions where sessions are stored
   * @param out where the walkthrough is printed
   * @return the demo, ready to run
   */
  public static Demo createDemo(StudentRepository students, SessionRepository sessions,
      PrintStream out) {
    ConsoleReport report = new ConsoleReport(out);
    return new Demo(new StudentWalkthrough(students, report),
        new SessionWalkthrough(sessions, report));
  }

  /** Runs the student section, then the session section. */
  public void runWalkthrough() {
    studentWalkthrough.runWalkthrough();
    sessionWalkthrough.runWalkthrough();
  }
}
