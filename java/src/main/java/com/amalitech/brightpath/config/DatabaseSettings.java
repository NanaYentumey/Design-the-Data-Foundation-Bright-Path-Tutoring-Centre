package com.amalitech.brightpath.config;

import java.util.Map;
import java.util.Objects;
import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;

/**
 * Connection settings for the Bright Path database. They come from the environment so that no
 * credentials live in the code or the repository.
 *
 * @param url the JDBC URL, for example {@code jdbc:postgresql://localhost:5432/brightpath}
 * @param user the database user
 * @param password the database password; empty when the server needs none
 */
public record DatabaseSettings(String url, String user, String password) {

  /** The environment variable holding the JDBC URL. */
  public static final String URL_VARIABLE = "BRIGHTPATH_DB_URL";
  /** The environment variable holding the database user. */
  public static final String USER_VARIABLE = "BRIGHTPATH_DB_USER";
  /** The environment variable holding the database password; may be unset. */
  public static final String PASSWORD_VARIABLE = "BRIGHTPATH_DB_PASSWORD";
  private static final String SCHEMA = "brightpath";

  /** Refuses missing settings; the password may be empty, but not missing. */
  public DatabaseSettings {
    Objects.requireNonNull(url, "url");
    Objects.requireNonNull(user, "user");
    Objects.requireNonNull(password, "password");
  }

  /**
   * Reads the settings from environment variables.
   *
   * @param environment the variables to read, usually {@code System.getenv()}
   * @return the settings
   * @throws MissingSettingException if the URL or user variable is missing or blank
   */
  public static DatabaseSettings readFromEnvironment(Map<String, String> environment) {
    return new DatabaseSettings(
        readRequiredVariable(environment, URL_VARIABLE),
        readRequiredVariable(environment, USER_VARIABLE),
        environment.getOrDefault(PASSWORD_VARIABLE, ""));
  }

  /** Returns a data source that connects with these settings to the {@code brightpath} schema. */
  public DataSource createDataSource() {
    PGSimpleDataSource dataSource = new PGSimpleDataSource();
    dataSource.setURL(url);
    dataSource.setUser(user);
    dataSource.setPassword(password);
    dataSource.setCurrentSchema(SCHEMA);
    return dataSource;
  }

  /** Describes the settings without the password, so they are safe to log. */
  @Override
  public String toString() {
    return "DatabaseSettings[url=" + url + ", user=" + user + ", password=****]";
  }

  private static String readRequiredVariable(Map<String, String> environment, String name) {
    String value = environment.get(name);
    if (value == null || value.isBlank()) {
      throw new MissingSettingException(name);
    }
    return value;
  }
}
