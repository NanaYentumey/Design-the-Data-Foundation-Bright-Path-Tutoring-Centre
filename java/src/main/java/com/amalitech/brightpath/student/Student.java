package com.amalitech.brightpath.student;

import java.util.Objects;

/**
 * A student as stored in the database.
 *
 * @param id the student's id
 * @param fullName the student's full name
 * @param guardianId the guardian who is billed for the student's sessions
 * @param active false once the student has left; their history is kept
 */
public record Student(int id, String fullName, int guardianId, boolean active) {

  /** Refuses a student without a name. */
  public Student {
    Objects.requireNonNull(fullName, "fullName");
  }
}
