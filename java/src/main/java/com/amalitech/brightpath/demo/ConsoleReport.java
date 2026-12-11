package com.amalitech.brightpath.demo;

import com.amalitech.brightpath.error.DataAccessException;
import java.io.PrintStream;

/**
 * Prints the walkthrough: section headings, lines, and the outcome of each action the database is
 * expected to refuse.
 */
public final class ConsoleReport {

  private final PrintStream out;

  /**
   * Creates the report.
   *
   * @param out where the walkthrough is printed
   */
  public ConsoleReport(PrintStream out) {
    this.out = out;
  }

  /** Prints a section heading after a blank line. */
  public void printHeading(String title) {
    out.printf("%n== %s ==%n", title);
  }

  /**
   * Prints one line.
   *
   * @param format the line, with {@link String#format} placeholders
   * @param values the values for the placeholders
   */
  public void printLine(String format, Object... values) {
    out.printf(format + "%n", values);
  }

  /**
   * Runs an action the database should refuse with exactly this exception, and prints the
   * outcome. An action that is allowed is printed as UNEXPECTED. Any other failure, such as a lost
   * connection, is not an expected refusal and travels up unchanged.
   *
   * @param description what the action tries to do
   * @param expected the exception the refusal should raise
   * @param action the action
   */
  public void showExpectedRefusal(String description,
      Class<? extends DataAccessException> expected, Runnable action) {
    try {
      action.run();
      printLine("UNEXPECTED: \"%s\" was allowed", description);
    } catch (DataAccessException refusal) {
      if (!expected.isInstance(refusal)) {
        throw refusal;
      }
      printLine("Refused as expected: %s%n    -> %s: %s", description,
          refusal.getClass().getSimpleName(), extractFirstLine(refusal.getMessage()));
    }
  }

  private String extractFirstLine(String message) {
    return message.lines().findFirst().orElse(message);
  }
}
