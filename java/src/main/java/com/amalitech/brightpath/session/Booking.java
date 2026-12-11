package com.amalitech.brightpath.session;

import java.util.List;
import java.util.Objects;

/**
 * A request to book students into a new session.
 *
 * @param slot the tutor's time and subject
 * @param capacity how many students the session can hold: 1 for one-to-one
 * @param studentIds the students to book; at least one
 */
public record Booking(Slot slot, int capacity, List<Integer> studentIds) {

  private static final int ONE_TO_ONE = 1;

  /** Checks the booking and keeps its own copy of the student list. */
  public Booking {
    Objects.requireNonNull(slot, "slot");
    Objects.requireNonNull(studentIds, "studentIds");
    if (capacity < ONE_TO_ONE) {
      throw new IllegalArgumentException("A session must hold at least one student");
    }
    if (studentIds.isEmpty()) {
      throw new IllegalArgumentException("A booking needs at least one student");
    }
    studentIds.forEach(studentId -> Objects.requireNonNull(studentId, "studentIds element"));
    studentIds = List.copyOf(studentIds);
  }

  /** Returns a one-to-one booking for a single student. */
  public static Booking createOneToOne(Slot slot, int studentId) {
    return new Booking(slot, ONE_TO_ONE, List.of(studentId));
  }
}
