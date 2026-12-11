package com.amalitech.brightpath;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.jdbc.Transactions;
import com.amalitech.brightpath.session.JdbcSessionRepository;
import com.amalitech.brightpath.student.JdbcStudentRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DemoTest {

  private static final int EXPECTED_REFUSALS = 4;
  private static final String EXPECTED_WALKTHROUGH = "demo-walkthrough.txt";
  /** "    -> SomeException: database wording" keeps only "    -> SomeException". */
  private static final Pattern REFUSAL_DETAIL = Pattern.compile("^(    -> \\w+): .*$");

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

  /**
   * Every line of the walkthrough, so leaving out any step or result is caught. The database's
   * own wording after each refused exception's name is dropped, because it can differ between
   * PostgreSQL versions and server languages.
   */
  @Test
  void run_printsExactlyTheExpectedWalkthrough() throws IOException {
    List<String> printed = runDemo().lines().map(DemoTest::dropDatabaseWording).toList();

    assertEquals(readExpectedWalkthrough(), printed);
  }

  private static String dropDatabaseWording(String line) {
    return REFUSAL_DETAIL.matcher(line).replaceFirst("$1");
  }

  private static List<String> readExpectedWalkthrough() throws IOException {
    try (InputStream expected = DemoTest.class.getResourceAsStream(EXPECTED_WALKTHROUGH)) {
      return new String(expected.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
    }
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
