package com.amalitech.brightpath.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.error.DataAccessException;
import com.amalitech.brightpath.error.SessionFullException;
import com.amalitech.brightpath.error.TutorDoubleBookedException;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConsoleReportTest {

  private static final String NL = System.lineSeparator();

  private ByteArrayOutputStream printed;
  private ConsoleReport report;

  @BeforeEach
  void createReport() {
    printed = new ByteArrayOutputStream();
    report = new ConsoleReport(new PrintStream(printed, true, StandardCharsets.UTF_8));
  }

  @Test
  void printHeading_printsTheTitleAfterABlankLine() {
    report.printHeading("Students");

    assertEquals(NL + "== Students ==" + NL, readPrinted());
  }

  @Test
  void printLine_fillsInThePlaceholders() {
    report.printLine("There are %d students", 7);

    assertEquals("There are 7 students" + NL, readPrinted());
  }

  @Test
  void showExpectedRefusal_printsTheRefusalWithItsFirstLine() {
    report.showExpectedRefusal("Double-book a tutor", TutorDoubleBookedException.class, () -> {
      throw new TutorDoubleBookedException("Could not book" + NL + "detail", null);
    });

    assertTrue(readPrinted().startsWith("Refused as expected: Double-book a tutor" + NL
        + "    -> TutorDoubleBookedException: Could not book" + NL));
  }

  @Test
  void showExpectedRefusal_flagsAnActionThatWasAllowed() {
    report.showExpectedRefusal("Double-book a tutor", TutorDoubleBookedException.class, () -> { });

    assertEquals("UNEXPECTED: \"Double-book a tutor\" was allowed" + NL, readPrinted());
  }

  @Test
  void showExpectedRefusal_letsAnyOtherFailureThrough() {
    DataAccessException lostConnection = new DataAccessException("connection lost", null);

    DataAccessException thrown = assertThrows(DataAccessException.class,
        () -> report.showExpectedRefusal("Fill a session", SessionFullException.class, () -> {
          throw lostConnection;
        }));

    assertSame(lostConnection, thrown);
    assertEquals("", readPrinted());
  }

  @Test
  void showExpectedRefusal_letsADifferentRulesRefusalThrough() {
    TutorDoubleBookedException otherRule = new TutorDoubleBookedException("clash", null);

    TutorDoubleBookedException thrown = assertThrows(TutorDoubleBookedException.class,
        () -> report.showExpectedRefusal("Fill a session", SessionFullException.class, () -> {
          throw otherRule;
        }));

    assertSame(otherRule, thrown);
    assertEquals("", readPrinted());
  }

  private String readPrinted() {
    return printed.toString(StandardCharsets.UTF_8);
  }
}
