package com.amalitech.brightpath.student;

/**
 * The details a caller supplies to create or change a student.
 *
 * @param fullName the student's full name; must not be blank
 * @param guardianId the guardian who is billed for the student's sessions
 */
public record StudentDetails(String fullName, int guardianId) {

  /** Checks the details before they reach the database. */
  public StudentDetails {
    if (fullName == null || fullName.isBlank()) {
      throw new IllegalArgumentException("A student needs a name");
    }
  }
}
