package com.amalitech.brightpath.session;

import com.amalitech.brightpath.error.InvalidSessionChangeException;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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

  private static final Set<Attendance> BEFORE_IT_HAPPENS =
      EnumSet.of(Attendance.BOOKED, Attendance.CANCELLED);
  private static final Set<Attendance> AFTER_IT_HAPPENED =
      EnumSet.of(Attendance.ATTENDED, Attendance.NO_SHOW, Attendance.CANCELLED);

  /** Keeps the session's own copy of the participant list. */
  public Session {
    participants = List.copyOf(participants);
  }

  /** Returns the session this one replaced, if it is a reschedule. */
  public Optional<Integer> replacedSession() {
    return Optional.ofNullable(rescheduledFromId);
  }

  /**
   * Checks that the session can be marked completed or cancelled.
   *
   * @param change what is being attempted, for example "cancelled"
   * @throws InvalidSessionChangeException if the session is not scheduled
   */
  public void checkCanBe(String change) {
    if (status != SessionStatus.SCHEDULED) {
      throw refusal("is " + status + "; only a scheduled session can be " + change);
    }
  }

  /**
   * Checks that the session can be moved to another time: it must be scheduled and still have a
   * student who has not cancelled, or the new session would hold the tutor's time for nobody.
   *
   * @throws InvalidSessionChangeException if it cannot be moved
   */
  public void checkCanBeRescheduled() {
    checkCanBe("rescheduled");
    if (participants.stream().allMatch(p -> p.attendance() == Attendance.CANCELLED)) {
      throw refusal("has no students left who have not cancelled; cancel it instead");
    }
  }

  /**
   * Checks that the session can be removed as a booking made in error: it must be scheduled,
   * have nothing recorded against it, and not be part of a reschedule chain.
   *
   * @throws InvalidSessionChangeException if removing it would delete history
   */
  public void checkCanBeRemoved() {
    checkCanBe("removed");
    if (replacedSession().isPresent()) {
      throw refusal("replaced session " + rescheduledFromId
          + "; removing it would break that history, so cancel it instead");
    }
    if (participants.stream().anyMatch(p -> p.attendance() != Attendance.BOOKED)) {
      throw refusal("has attendance recorded, so it is history and cannot be removed");
    }
  }

  /**
   * Checks that this attendance can be recorded: before a session only a booking or a
   * cancellation makes sense, after it attended, no-show or cancelled, and a session that was
   * called off or moved takes no attendance at all.
   *
   * @param attendance the attendance to record
   * @throws InvalidSessionChangeException if it cannot apply to this session
   */
  public void checkCanRecord(Attendance attendance) {
    Set<Attendance> allowed = switch (status) {
      case SCHEDULED -> BEFORE_IT_HAPPENS;
      case COMPLETED -> AFTER_IT_HAPPENED;
      case CANCELLED, RESCHEDULED -> Set.of();
    };
    if (!allowed.contains(attendance)) {
      throw refusal("is " + status + ", so attendance cannot be recorded as " + attendance);
    }
  }

  private InvalidSessionChangeException refusal(String reason) {
    return new InvalidSessionChangeException("Session " + id + " " + reason);
  }
}
