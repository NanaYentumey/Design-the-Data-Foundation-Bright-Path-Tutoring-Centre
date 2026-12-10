package com.amalitech.brightpath.session;

/** What one student did about one session. */
public enum Attendance {
  /** Booked; the session has not happened yet, or nothing has been recorded. */
  BOOKED,
  /** Took part. Only attended sessions are billed. */
  ATTENDED,
  /** Did not turn up. */
  NO_SHOW,
  /** The student cancelled. */
  CANCELLED
}
