package com.amalitech.brightpath.session;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Where a session is in its life, from the tutor's side, and which attendance can be recorded in
 * that state: attendance must describe something that could have happened.
 */
public enum SessionStatus {
  /** Booked and not yet taken place. Occupies the tutor's time. A student can only cancel. */
  SCHEDULED(Attendance.BOOKED, Attendance.CANCELLED),
  /** Took place. Occupies the tutor's time. Each student attended, missed it or cancelled. */
  COMPLETED(Attendance.ATTENDED, Attendance.NO_SHOW, Attendance.CANCELLED),
  /** Called off. Frees the tutor's time. Takes no attendance. */
  CANCELLED,
  /** Replaced by a session at another time, which points back at this one. Takes no attendance. */
  RESCHEDULED;

  private final Set<Attendance> recordableAttendance;

  SessionStatus(Attendance... recordableAttendance) {
    this.recordableAttendance = Set.of(recordableAttendance);
  }

  /** Returns whether this attendance can be recorded for a session in this state. */
  public boolean allowsRecording(Attendance attendance) {
    return recordableAttendance.contains(Objects.requireNonNull(attendance, "attendance"));
  }

  /** Returns the state's name as it reads in a sentence, for example "cancelled". */
  public String formatForSentence() {
    return name().toLowerCase(Locale.ROOT);
  }
}
