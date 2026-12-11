package com.amalitech.brightpath;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.error.RuleViolationException;
import java.sql.SQLException;

/** Checks the parts of a database refusal that this code writes, not the database's own wording. */
public final class RefusalAssertions {

  private RefusalAssertions() {}

  /**
   * Asserts that a refusal says what was being attempted and keeps the database's error as its
   * cause. The database's wording after the prefix varies between PostgreSQL versions, so it is
   * not checked.
   *
   * @param refusal the exception the code threw
   * @param purpose what was being attempted, as the code names it, for example "book a session"
   */
  public static void assertRefusedByDatabase(RuleViolationException refusal, String purpose) {
    assertAll(
        () -> assertTrue(refusal.getMessage().startsWith("Could not " + purpose + ": "),
            () -> "unexpected message: " + refusal.getMessage()),
        () -> assertInstanceOf(SQLException.class, refusal.getCause()));
  }
}
