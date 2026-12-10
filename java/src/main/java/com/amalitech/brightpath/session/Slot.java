package com.amalitech.brightpath.session;

import java.time.LocalDateTime;

/**
 * A tutor's time for one subject.
 *
 * @param tutorId the tutor
 * @param subjectId the subject taught
 * @param startsAt when it starts, in the centre's local time
 * @param durationMinutes how long it lasts; must be positive
 */
public record Slot(int tutorId, int subjectId, LocalDateTime startsAt, int durationMinutes) {

  /** Checks the slot before it reaches the database. */
  public Slot {
    if (startsAt == null) {
      throw new IllegalArgumentException("A slot needs a start time");
    }
    if (durationMinutes <= 0) {
      throw new IllegalArgumentException("A slot must last at least a minute");
    }
  }

  /** Returns the same tutor, subject and length at a different start time. */
  public Slot movedTo(LocalDateTime newStart) {
    return new Slot(tutorId, subjectId, newStart, durationMinutes);
  }
}
