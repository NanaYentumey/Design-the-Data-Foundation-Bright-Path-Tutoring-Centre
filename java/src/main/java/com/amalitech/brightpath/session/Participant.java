package com.amalitech.brightpath.session;

import java.util.Objects;

/**
 * One student booked into a session.
 *
 * @param studentId the student
 * @param attendance what the student did about the session
 */
public record Participant(int studentId, Attendance attendance) {

  /** Refuses a participant without an attendance. */
  public Participant {
    Objects.requireNonNull(attendance, "attendance");
  }
}
