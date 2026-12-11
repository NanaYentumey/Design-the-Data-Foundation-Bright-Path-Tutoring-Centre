package com.amalitech.brightpath.student;

import java.util.Objects;

/**
 * A student to add.
 *
 * @param name the student's full name
 * @param guardianId the guardian who is billed for the student's sessions
 */
public record NewStudent(StudentName name, int guardianId) {

  /** Refuses a student without a name. */
  public NewStudent {
    Objects.requireNonNull(name, "name");
  }
}
