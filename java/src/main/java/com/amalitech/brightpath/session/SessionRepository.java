package com.amalitech.brightpath.session;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Books, finds and changes sessions without ever rewriting their history: moving a session
 * creates a new one linked to the old, and only a session booked in error can be removed.
 */
public interface SessionRepository {

  /**
   * Books a session and its students in one transaction: either all of it is stored or none.
   *
   * @param booking the slot, capacity and students
   * @return the stored session
   * @throws com.amalitech.brightpath.error.TutorDoubleBookedException if the tutor already has a
   *     session at an overlapping time
   * @throws com.amalitech.brightpath.error.SessionFullException if there are more students than
   *     places
   * @throws com.amalitech.brightpath.error.MissingRateException if a student has no hourly rate
   *     in force on the session date
   */
  Session book(Booking booking);

  /** Returns the session with this id and its students, or an empty result if there is none. */
  Optional<Session> findById(int sessionId);

  /**
   * Moves a scheduled session to a new start time. The old session is kept, marked RESCHEDULED,
   * and the new one points back at it, so the full history survives for any dispute.
   *
   * @param sessionId the session to move
   * @param newStart the new start time
   * @return the new session
   * @throws com.amalitech.brightpath.error.InvalidSessionChangeException if the session is not
   *     scheduled
   * @throws com.amalitech.brightpath.error.TutorDoubleBookedException if the new time clashes
   */
  Session reschedule(int sessionId, LocalDateTime newStart);

  /**
   * Records that a scheduled session took place.
   *
   * @throws com.amalitech.brightpath.error.InvalidSessionChangeException if it is not scheduled
   */
  Session markCompleted(int sessionId);

  /**
   * Calls off a scheduled session, freeing the tutor's time.
   *
   * @throws com.amalitech.brightpath.error.InvalidSessionChangeException if it is not scheduled
   */
  Session cancel(int sessionId);

  /**
   * Records what one student did about a session.
   *
   * @param sessionId the session
   * @param update the student and their attendance
   * @return the session as now stored
   * @throws com.amalitech.brightpath.error.InvalidSessionChangeException if that attendance cannot
   *     apply to the session in its current state
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if the student is not booked
   *     into the session
   */
  Session recordAttendance(int sessionId, Participant update);

  /**
   * Removes a session that was booked by mistake. Only a scheduled session with nothing recorded
   * against it can be removed; the removal itself is kept in the audit trail.
   *
   * @throws com.amalitech.brightpath.error.InvalidSessionChangeException if the session has
   *     history
   */
  void deleteBookingMadeInError(int sessionId);
}
