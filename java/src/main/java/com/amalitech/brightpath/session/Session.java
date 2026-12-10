package com.amalitech.brightpath.session;

import java.util.List;
import java.util.Optional;

/**
 * A session as stored in the database, with the students booked into it.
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

  /** Keeps the session's own copy of the participant list. */
  public Session {
    participants = List.copyOf(participants);
  }

  /** Returns the session this one replaced, if it is a reschedule. */
  public Optional<Integer> replacedSession() {
    return Optional.ofNullable(rescheduledFromId);
  }
}
