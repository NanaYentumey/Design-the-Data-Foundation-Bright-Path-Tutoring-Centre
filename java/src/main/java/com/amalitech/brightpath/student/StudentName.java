package com.amalitech.brightpath.student;

import java.util.Objects;

/**
 * A student's full name, checked once here wherever a name enters the system.
 *
 * @param value the name; must not be blank
 */
public record StudentName(String value) {

  /** Refuses a missing or blank name before it reaches the database. */
  public StudentName {
    Objects.requireNonNull(value, "name");
    if (value.isBlank()) {
      throw new IllegalArgumentException("A student needs a name");
    }
  }
}
