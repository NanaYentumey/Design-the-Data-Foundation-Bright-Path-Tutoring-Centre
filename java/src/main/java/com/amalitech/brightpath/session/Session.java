package com.amalitech.brightpath.session;

import com.amalitech.brightpath.error.InvalidSessionChangeException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A session as stored in the database, with the students booked into it, and the rules for how
 * it may change. History is never rewritten: only a scheduled session can be moved, completed,
 * cancelled or removed, and attendance can only be recorded for what can actually have happened.
 *
 * @param id the session's id
 * @param slot the tutor, subject, start and length
 * @param capacity how many students it can hold
 * @param status where the session is in its life
 * @param rescheduledFromId the session this one replaced, or {@code null} if it is not a
 *     reschedule
 * @param participants the students booked into it, ordered by student id
 */
public record Session(
    int id,
    Slot slot,
    int capacity,
    SessionStatus status,
    Integer rescheduledFromId,
    List<Participant> participants) {

  /** Refuses a missing slot, status or participant list, and keeps its own copy of the list. */
  public Session {
    Objects.requireNonNull(slot, "slot");
    Objects.requireNonNull(status, "status");
    participants = List.copyOf(Objects.requireNonNull(participants, "participants"));
  }

  /** Returns the session this one replaced, if it is a reschedule. */
  public Optional<Integer> replacedSession() {
    return Optional.ofNullable(rescheduledFromId);
  }

  /**
   * Checks that the session can move to a new state, such as completed or cancelled.
   *
   * @param target the state it would move to
   * @throws InvalidSessionChangeException if the session is not scheduled
   */
  public void checkCanMoveTo(SessionStatus target) {
    Objects.requireNonNull(target, "target");
    requireScheduled(target.formatForSentence());
  }

  /**
   * Checks that the session can be moved to another time: it must be scheduled and still have a
   * student who has not cancelled, or the new session would hold the tutor's time for nobody.
   *
   * @throws InvalidSessionChangeException if it cannot be moved
   */
  public void checkCanBeRescheduled() {
    checkCanMoveTo(SessionStatus.RESCHEDULED);
    if (participants.stream().allMatch(p -> p.attendance() == Attendance.CANCELLED)) {
      throw createRefusal("has no students left who have not cancelled; cancel it instead");
    }
  }

  /**
   * Checks that the session can be removed as a booking made in error: it must be scheduled,
   * have nothing recorded against it, and not be part of a reschedule chain.
   *
   * @throws InvalidSessionChangeException if removing it would delete history
   */
  public void checkCanBeRemoved() {
    requireScheduled("removed");
    if (replacedSession().isPresent()) {
      throw createRefusal("replaced session " + rescheduledFromId
          + "; removing it would break that history, so cancel it instead");
    }
    if (participants.stream().anyMatch(p -> p.attendance() != Attendance.BOOKED)) {
      throw createRefusal("has attendance recorded, so it is history and cannot be removed");
    }
  }

  /**
   * Checks that this attendance can be recorded in the session's current state.
   *
   * @param attendance the attendance to record
   * @throws InvalidSessionChangeException if it cannot apply to this session
   * @see SessionStatus#allowsRecording(Attendance)
   */
  public void checkCanRecord(Attendance attendance) {
    if (!status.allowsRecording(attendance)) {
      throw createRefusal("is " + status + ", so attendance cannot be recorded as " + attendance);
    }
  }

  private void requireScheduled(String change) {
    if (status != SessionStatus.SCHEDULED) {
      throw createRefusal("is " + status + "; only a scheduled session can be " + change);
    }
  }

  private InvalidSessionChangeException createRefusal(String reason) {
    return new InvalidSessionChangeException("Session " + id + " " + reason);
  }
}
