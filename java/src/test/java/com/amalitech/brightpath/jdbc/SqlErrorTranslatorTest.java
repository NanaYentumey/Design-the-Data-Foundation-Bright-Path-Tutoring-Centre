package com.amalitech.brightpath.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.error.DataAccessException;
import com.amalitech.brightpath.error.GuardianChangeRefusedException;
import com.amalitech.brightpath.error.MissingRateException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.postgresql.util.ServerErrorMessage;

class SqlErrorTranslatorTest {

  @Test
  void doubleBookingRule_becomesTutorDoubleBooked() {
    DataAccessException translated =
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

    DataAccessException translated = translateBookingFailure(failure);

    assertEquals(DataAccessException.class, translated.getClass());
    assertSame(failure, translated.getCause());
  }

  @Test
  void message_saysWhatWasBeingAttempted() {
    DataAccessException translated = translateBookingFailure(new SQLException("boom"));

    assertTrue(translated.getMessage().startsWith("Could not book a session: boom"));
  }

  private static DataAccessException translateBookingFailure(SQLException failure) {
    return new SqlErrorTranslator().translateDatabaseError(failure, "book a session");
  }

  private static PSQLException createServerError(String sqlState, String constraint) {
    String fields = "SERROR\0C" + sqlState + "\0Mrefused\0"
        + (constraint == null ? "" : "n" + constraint + "\0");
    return new PSQLException(new ServerErrorMessage(fields));
  }
}
