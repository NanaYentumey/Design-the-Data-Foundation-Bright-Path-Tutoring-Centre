package com.amalitech.brightpath.jdbc;

import com.amalitech.brightpath.error.GuardianChangeRefusedException;
import com.amalitech.brightpath.error.MissingRateException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import java.util.List;
import java.util.Objects;

/**
 * The database refusals this application knows by name: each constraint or trigger in
 * {@code db/01_schema.sql} that enforces a business rule, and the exception it becomes. When the
 * schema gains a rule, this is the only file that changes.
 */
public final class KnownErrorRules {

  private static final String EXCLUSION_VIOLATION = "23P01";
  private static final String CHECK_VIOLATION = "23514";
  private static final String FOREIGN_KEY_VIOLATION = "23503";
  /** Raised by ON DELETE RESTRICT foreign keys, which name their constraint. */
  private static final String RESTRICT_VIOLATION = "23001";

  /** Every known refusal, most specific first. */
  public static final List<ErrorRule> ALL = List.of(
      new ErrorRule(EXCLUSION_VIOLATION, "tutor_not_double_booked"::equals,
          TutorDoubleBookedException::new),
      new ErrorRule(CHECK_VIOLATION, "session_within_capacity"::equals,
          SessionFullException::new),
      new ErrorRule(CHECK_VIOLATION, "booking_has_rate"::equals, MissingRateException::new),
      new ErrorRule(CHECK_VIOLATION, "student_guardian_fixed_once_booked"::equals,
          GuardianChangeRefusedException::new),
      new ErrorRule(FOREIGN_KEY_VIOLATION, anyConstraint -> true,
          ReferentialIntegrityException::new),
      new ErrorRule(RESTRICT_VIOLATION, Objects::nonNull, ReferentialIntegrityException::new));

  private KnownErrorRules() {}
}
