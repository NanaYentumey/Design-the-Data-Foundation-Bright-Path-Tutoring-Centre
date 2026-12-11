package com.amalitech.brightpath.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.error.BrightPathException;
import com.amalitech.brightpath.error.DataAccessException;
import com.amalitech.brightpath.error.GuardianChangeRefusedException;
import com.amalitech.brightpath.error.MissingRateException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.error.RuleViolationException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.postgresql.util.ServerErrorMessage;

class SqlErrorTranslatorTest {

  @Test
  void doubleBookingRule_becomesTutorDoubleBooked() {
    BrightPathException translated =
        translateBookingFailure(createServerError("23P01", "tutor_not_double_booked"));

    assertInstanceOf(TutorDoubleBookedException.class, translated);
  }

  @Test
  void otherExclusionConstraint_staysGeneric() {
    assertEquals(DataAccessException.class,
        translateBookingFailure(createServerError("23P01", "some_other_rule")).getClass());
  }

  @Test
  void capacityRule_becomesSessionFull() {
    assertInstanceOf(SessionFullException.class,
        translateBookingFailure(createServerError("23514", "session_within_capacity")));
  }

  @Test
  void otherCheckConstraint_staysGeneric() {
    assertEquals(DataAccessException.class,
        translateBookingFailure(createServerError("23514", "student_full_name_check")).getClass());
  }

  @Test
  void rateRule_becomesMissingRate() {
    assertInstanceOf(MissingRateException.class,
        translateBookingFailure(createServerError("23514", "booking_has_rate")));
  }

  @Test
  void guardianRule_becomesGuardianChangeRefused() {
    assertInstanceOf(GuardianChangeRefusedException.class,
        translateBookingFailure(createServerError("23514", "student_guardian_fixed_once_booked")));
  }

  @Test
  void foreignKeyViolation_becomesReferentialIntegrity() {
    assertInstanceOf(ReferentialIntegrityException.class,
        translateBookingFailure(createServerError("23503", "student_guardian_id_fkey")));
  }

  @Test
  void restrictForeignKey_becomesReferentialIntegrity() {
    assertInstanceOf(ReferentialIntegrityException.class,
        translateBookingFailure(createServerError("23001", "student_rate_student_id_fkey")));
  }

  @Test
  void restrictWithoutAConstraint_staysGeneric() {
    assertEquals(DataAccessException.class,
        translateBookingFailure(createServerError("23001", null)).getClass());
  }

  @Test
  void errorWithoutServerDetail_staysGeneric() {
    PSQLException noDetail = new PSQLException("connection lost", PSQLState.CONNECTION_FAILURE);

    assertEquals(DataAccessException.class, translateBookingFailure(noDetail).getClass());
  }

  @Test
  void nonPostgresError_staysGenericAndKeepsItsCause() {
    SQLException failure = new SQLException("driver problem", "23P01");

    BrightPathException translated = translateBookingFailure(failure);

    assertEquals(DataAccessException.class, translated.getClass());
    assertSame(failure, translated.getCause());
  }

  /** Without PostgreSQL's details the constraint is unknown, so a restrict code proves nothing. */
  @Test
  void nonPostgresRestrictError_staysGeneric() {
    SQLException failure = new SQLException("driver problem", "23001");

    assertEquals(DataAccessException.class, translateBookingFailure(failure).getClass());
  }

  @Test
  void message_saysWhatWasBeingAttempted() {
    BrightPathException translated = translateBookingFailure(new SQLException("boom"));

    assertTrue(translated.getMessage().startsWith("Could not book a session: boom"));
  }

  @Test
  void knownRule_isARuleViolationNotADatabaseFailure() {
    BrightPathException translated =
        translateBookingFailure(createServerError("23P01", "tutor_not_double_booked"));

    assertInstanceOf(RuleViolationException.class, translated);
    assertFalse(translated instanceof DataAccessException);
  }

  @Test
  void translateDatabaseError_usesOnlyTheRulesItWasGiven() {
    ErrorRule anyCheck = new ErrorRule("23514", anyConstraint -> true, SessionFullException::new);
    SqlErrorTranslator translator = new SqlErrorTranslator(List.of(anyCheck));

    assertInstanceOf(SessionFullException.class, translator.translateDatabaseError(
        createServerError("23514", "a_rule_added_later"), "book a session"));
  }

  private static BrightPathException translateBookingFailure(SQLException failure) {
    return new SqlErrorTranslator(KnownErrorRules.ALL)
        .translateDatabaseError(failure, "book a session");
  }

  private static PSQLException createServerError(String sqlState, String constraint) {
    String fields = "SERROR\0C" + sqlState + "\0Mrefused\0"
        + (constraint == null ? "" : "n" + constraint + "\0");
    return new PSQLException(new ServerErrorMessage(fields));
  }
}
