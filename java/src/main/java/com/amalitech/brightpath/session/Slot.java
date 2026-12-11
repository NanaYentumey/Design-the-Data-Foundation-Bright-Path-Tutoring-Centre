package com.amalitech.brightpath.session;

import java.time.LocalDateTime;

/**
 * A tutor's time for one subject.
 *
 * @param tutorId the tutor
 * @param subjectId the subject taught
 * @param startsAt when it starts, in the centre's local time
 * @param durationMinutes how long it lasts: from 1 minute to a working day
 */
public record Slot(int tutorId, int subjectId, LocalDateTime startsAt, int durationMinutes) {

  /** The longest session allowed: a working day. Matches the check on {@code session}. */
  public static final int MAX_DURATION_MINUTES = 480;

  /** Checks the slot before it reaches the database. */
  public Slot {
    if (startsAt == null) {
      throw new IllegalArgumentException("A slot needs a start time");
    }
    if (durationMinutes <= 0 || durationMinutes > MAX_DURATION_MINUTES) {
      throw new IllegalArgumentException(
          "A slot must last between 1 and " + MAX_DURATION_MINUTES + " minutes");
    }
  }

  /** Returns the same tutor, subject and length at a different start time. */
  public Slot copyWithStart(LocalDateTime newStart) {
    return new Slot(tutorId, subjectId, newStart, durationMinutes);
  }
}
