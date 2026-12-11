package com.amalitech.brightpath.session;

import com.amalitech.brightpath.jdbc.Transactions;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Stores sessions in PostgreSQL. Each operation is one transaction: it locks the session it
 * changes, asks the {@link Session} whether the change is allowed, then writes it. The
 * double-booking and capacity rules are enforced by the database itself and reach the caller as
 * {@link com.amalitech.brightpath.error.TutorDoubleBookedException} and
 * {@link com.amalitech.brightpath.error.SessionFullException}.
 */
public final class JdbcSessionRepository implements SessionRepository {

  private final Transactions transactions;

  /**
   * Creates the repository.
   *
   * @param transactions runs each operation in its own transaction
   */
  public JdbcSessionRepository(Transactions transactions) {
    this.transactions = Objects.requireNonNull(transactions, "transactions");
  }

  @Override
  public Session book(Booking booking) {
    Objects.requireNonNull(booking, "booking");
    return runInSessionTransaction("book a session", statements -> {
      int sessionId = statements.insertSession(NewSession.createFor(booking));
      for (int studentId : booking.studentIds()) {
        statements.addParticipant(sessionId, studentId);
      }
      return statements.loadSession(sessionId);
    });
  }

  @Override
  public Optional<Session> findById(int sessionId) {
    return runInSessionTransaction("find session " + sessionId,
        statements -> statements.findSession(sessionId));
  }

  @Override
  public Session reschedule(int sessionId, LocalDateTime newStart) {
    Objects.requireNonNull(newStart, "newStart");
    return runInSessionTransaction("reschedule session " + sessionId, statements -> {
      Session old = statements.loadAndLock(sessionId);
      old.checkCanBeRescheduled();
      statements.setStatus(sessionId, SessionStatus.RESCHEDULED);
      int newSessionId = statements.insertSession(NewSession.createReplacement(old, newStart));
      statements.copyActiveParticipants(sessionId, newSessionId);
      return statements.loadSession(newSessionId);
    });
  }

  @Override
  public Session markCompleted(int sessionId) {
    return changeStatusTo(sessionId, SessionStatus.COMPLETED);
  }

  @Override
  public Session cancel(int sessionId) {
    return changeStatusTo(sessionId, SessionStatus.CANCELLED);
  }

  @Override
  public Session recordAttendance(int sessionId, Participant update) {
    Objects.requireNonNull(update, "update");
    return runInSessionTransaction("record attendance for session " + sessionId, statements -> {
      statements.loadAndLock(sessionId).checkCanRecord(update.attendance());
      statements.setAttendance(sessionId, update);
      return statements.loadSession(sessionId);
    });
  }

  @Override
  public void deleteBookingMadeInError(int sessionId) {
    runInSessionTransaction("remove session " + sessionId, statements -> {
      statements.loadAndLock(sessionId).checkCanBeRemoved();
      statements.deleteSession(sessionId);
      return null;
    });
  }

  private Session changeStatusTo(int sessionId, SessionStatus target) {
    String purpose = "mark session " + sessionId + " " + target.formatForSentence();
    return runInSessionTransaction(purpose, statements -> {
      statements.loadAndLock(sessionId).checkCanMoveTo(target);
      statements.setStatus(sessionId, target);
      return statements.loadSession(sessionId);
    });
  }

  private <T> T runInSessionTransaction(String purpose, SessionWork<T> work) {
    return transactions.runInTransaction(purpose, sql -> work.run(new SessionStatements(sql)));
  }

  /** Work on sessions inside one transaction. */
  @FunctionalInterface
  private interface SessionWork<T> {
    T run(SessionStatements statements) throws SQLException;
  }
}
