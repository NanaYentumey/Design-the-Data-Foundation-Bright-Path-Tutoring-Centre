package com.amalitech.brightpath.session;

/** Where a session is in its life, from the tutor's side. */
public enum SessionStatus {
  /** Booked and not yet taken place. Occupies the tutor's time. */
  SCHEDULED,
  /** Took place. Occupies the tutor's time. */
  COMPLETED,
  /** Called off. Frees the tutor's time. */
  CANCELLED,
  /** Replaced by a session at another time, which points back at this one. Frees the time. */
  RESCHEDULED
}
