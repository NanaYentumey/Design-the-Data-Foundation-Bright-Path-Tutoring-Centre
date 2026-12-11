package com.amalitech.brightpath.session;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * The columns of a new session row: a fresh booking, or the session that replaces a rescheduled
 * one.
 *
 * @param slot the tutor, subject, start and length
 * @param capacity how many students it can hold
 * @param replacesSessionId the session it replaces, or {@code null} for a fresh booking
 */
record NewSession(Slot slot, int capacity, Integer replacesSessionId) {

  /** Refuses a new session without a slot. */
  NewSession {
    Objects.requireNonNull(slot, "slot");
  }

  /** Returns the row for a fresh booking. */
  static NewSession createFor(Booking booking) {
    return new NewSession(booking.slot(), booking.capacity(), null);
  }

  /** Returns the row for the session that replaces {@code old} at a new start time. */
  static NewSession createReplacement(Session old, LocalDateTime newStart) {
    return new NewSession(old.slot().copyWithStart(newStart), old.capacity(), old.id());
  }
}
