package com.amalitech.brightpath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.jdbc.Transactions;
import com.amalitech.brightpath.session.JdbcSessionRepository;
import com.amalitech.brightpath.student.JdbcStudentRepository;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DemoTest {

  private static final int EXPECTED_REFUSALS = 4;

  @BeforeEach
  void resetDatabase() {
    TestDatabase.resetToSeedData();
  }

  @Test
  void run_showsEveryExpectedRefusalAndNothingUnexpected() {
    String output = runDemo();

    assertEquals(EXPECTED_REFUSALS, output.lines()
        .filter(line -> line.startsWith("Refused as expected")).count());
    assertFalse(output.contains("UNEXPECTED"));
    assertTrue(output.contains("TutorDoubleBookedException"));
  }

  @Test
  void run_canBeRepeatedOnTheSameDatabase() {
    runDemo();

    String secondRun = runDemo();

    assertFalse(secondRun.contains("UNEXPECTED"));
  }

  private static String runDemo() {
    ByteArrayOutputStream captured = new ByteArrayOutputStream();
    Transactions transactions = TestDatabase.createTransactions();
    try (PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8)) {
      Demo.createDemo(new JdbcStudentRepository(transactions),
          new JdbcSessionRepository(transactions), out).runWalkthrough();
    }
    return captured.toString(StandardCharsets.UTF_8);
  }
}
