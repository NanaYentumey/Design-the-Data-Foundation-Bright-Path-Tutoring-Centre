package com.amalitech.brightpath.config;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;

class DatabaseSettingsTest {

  private static final String URL = "jdbc:postgresql://localhost:5432/brightpath";

  @Test
  void readFromEnvironment_readsAllThreeVariables() {
    DatabaseSettings settings = DatabaseSettings.readFromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, URL,
        DatabaseSettings.USER_VARIABLE, "brightpath",
        DatabaseSettings.PASSWORD_VARIABLE, "secret"));

    assertEquals(new DatabaseSettings(URL, "brightpath", "secret"), settings);
  }

  @Test
  void readFromEnvironment_allowsNoPassword() {
    DatabaseSettings settings = DatabaseSettings.readFromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, URL, DatabaseSettings.USER_VARIABLE, "brightpath"));

    assertEquals("", settings.password());
  }

  @Test
  void readFromEnvironment_namesTheMissingVariable() {
    MissingSettingException missing = assertThrows(MissingSettingException.class,
        () -> DatabaseSettings.readFromEnvironment(Map.of(DatabaseSettings.USER_VARIABLE, "x")));

    assertEquals("Set the environment variable BRIGHTPATH_DB_URL"
        + " (see README: running the Java layer)", missing.getMessage());
  }

  @Test
  void readFromEnvironment_refusesABlankVariable() {
    MissingSettingException missing = assertThrows(MissingSettingException.class,
        () -> DatabaseSettings.readFromEnvironment(Map.of(
            DatabaseSettings.URL_VARIABLE, URL, DatabaseSettings.USER_VARIABLE, " ")));

    assertEquals("Set the environment variable BRIGHTPATH_DB_USER"
        + " (see README: running the Java layer)", missing.getMessage());
  }

  @Test
  void databaseSettings_refusesAMissingPassword() {
    NullPointerException refused = assertThrows(NullPointerException.class,
        () -> new DatabaseSettings(URL, "brightpath", null));

    assertEquals("password", refused.getMessage());
  }

  @Test
  void toString_neverShowsThePassword() {
    String text = new DatabaseSettings(URL, "brightpath", "secret").toString();

    assertFalse(text.contains("secret"));
    assertTrue(text.contains(URL));
  }

  @Test
  void createDataSource_connectsToTheBrightpathSchema() {
    PGSimpleDataSource dataSource =
        (PGSimpleDataSource) new DatabaseSettings(URL, "brightpath", "secret").createDataSource();

    assertEquals("brightpath", dataSource.getCurrentSchema());
    assertEquals("brightpath", dataSource.getUser());
  }

  @Test
  void createDataSource_usesTheGivenUrlAndPassword() {
    PGSimpleDataSource dataSource =
        (PGSimpleDataSource) new DatabaseSettings(URL, "brightpath", "secret").createDataSource();

    assertAll(
        () -> assertEquals("localhost", dataSource.getServerNames()[0]),
        () -> assertEquals(5432, dataSource.getPortNumbers()[0]),
        () -> assertEquals("brightpath", dataSource.getDatabaseName()),
        () -> assertEquals("secret", dataSource.getPassword()));
  }
}
