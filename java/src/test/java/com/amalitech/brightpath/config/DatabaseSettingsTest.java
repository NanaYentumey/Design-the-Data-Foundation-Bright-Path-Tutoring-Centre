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
    IllegalStateException missing = assertThrows(IllegalStateException.class,
        () -> DatabaseSettings.readFromEnvironment(Map.of(DatabaseSettings.USER_VARIABLE, "x")));

    assertTrue(missing.getMessage().contains(DatabaseSettings.URL_VARIABLE));
  }

  @Test
  void readFromEnvironment_refusesABlankVariable() {
    assertThrows(IllegalStateException.class, () -> DatabaseSettings.readFromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, URL, DatabaseSettings.USER_VARIABLE, " ")));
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
