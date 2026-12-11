package com.amalitech.brightpath;

import com.amalitech.brightpath.config.DatabaseSettings;
import com.amalitech.brightpath.jdbc.KnownErrorRules;
import com.amalitech.brightpath.jdbc.SqlErrorTranslator;
import com.amalitech.brightpath.jdbc.TransactionRunner;
import com.amalitech.brightpath.jdbc.Transactions;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;

/**
 * The test database: a separate database, named by its own environment variables so tests can
 * never touch the real one. Each test rebuilds it from the scripts in {@code db/}.
 */
public final class TestDatabase {

  /** The staff id of the centre manager, the only staff member the seed creates. */
  public static final int CENTRE_MANAGER = 1;
  private static final Path SCRIPTS = locateDatabaseScripts();
  private static final List<String> BUILD_ORDER = List.of(
      "01_schema.sql", "02_audit.sql", "03_seed.sql", "04_billing_statement.sql");
  private static final DataSource DATA_SOURCE = readSettings().createDataSource();

  private TestDatabase() {}

  /**
   * Finds the repository's {@code db/} folder from where the compiled tests live
   * ({@code java/target/test-classes}), so the tests work whatever folder they are started from.
   */
  private static Path locateDatabaseScripts() {
    try {
      Path testClasses =
          Path.of(TestDatabase.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      return testClasses.resolve("../../../db").normalize();
    } catch (URISyntaxException e) {
      throw new IllegalStateException("Could not locate the compiled test classes", e);
    }
  }

  /** Drops and rebuilds the schema with the seed data. */
  public static void resetToSeedData() {
    try (Connection connection = DATA_SOURCE.getConnection();
        Statement statement = connection.createStatement()) {
      for (String script : BUILD_ORDER) {
        statement.execute(Files.readString(SCRIPTS.resolve(script)));
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Could not rebuild the test database", e);
    } catch (IOException e) {
      throw new UncheckedIOException("Could not read the database scripts", e);
    }
  }

  /** Returns transactions run on behalf of the centre manager. */
  public static Transactions createTransactions() {
    return new TransactionRunner(DATA_SOURCE, () -> CENTRE_MANAGER,
        new SqlErrorTranslator(KnownErrorRules.ALL));
  }

  /** Returns the test data source. */
  public static DataSource getDataSource() {
    return DATA_SOURCE;
  }

  /**
   * Runs a query that returns one number, for checking what is stored.
   *
   * @param sql a fixed query written in the test; parameters are bound, never pasted in
   * @param parameters values for the query's placeholders
   * @return the number
   */
  public static long queryNumber(String sql, Object... parameters) {
    try (Connection connection = DATA_SOURCE.getConnection();
        PreparedStatement statement = connection.prepareStatement(sql)) {
      for (int i = 0; i < parameters.length; i++) {
        statement.setObject(i + 1, parameters[i]);
      }
      try (ResultSet rows = statement.executeQuery()) {
        rows.next();
        return rows.getLong(1);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Test query failed: " + sql, e);
    }
  }

  private static DatabaseSettings readSettings() {
    Map<String, String> environment = System.getenv();
    return DatabaseSettings.readFromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, environment.getOrDefault("BRIGHTPATH_TEST_DB_URL", ""),
        DatabaseSettings.USER_VARIABLE, environment.getOrDefault("BRIGHTPATH_TEST_DB_USER", ""),
        DatabaseSettings.PASSWORD_VARIABLE,
        environment.getOrDefault("BRIGHTPATH_TEST_DB_PASSWORD", "")));
  }
}
