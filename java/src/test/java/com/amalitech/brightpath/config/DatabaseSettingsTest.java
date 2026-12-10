package com.amalitech.brightpath.config;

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
  void fromEnvironment_readsAllThreeVariables() {
    DatabaseSettings settings = DatabaseSettings.fromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, URL,
        DatabaseSettings.USER_VARIABLE, "brightpath",
        DatabaseSettings.PASSWORD_VARIABLE, "secret"));

    assertEquals(new DatabaseSettings(URL, "brightpath", "secret"), settings);
  }

  @Test
  void fromEnvironment_allowsNoPassword() {
    DatabaseSettings settings = DatabaseSettings.fromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, URL, DatabaseSettings.USER_VARIABLE, "brightpath"));

    assertEquals("", settings.password());
  }

  @Test
  void fromEnvironment_namesTheMissingVariable() {
    IllegalStateException missing = assertThrows(IllegalStateException.class,
        () -> DatabaseSettings.fromEnvironment(Map.of(DatabaseSettings.USER_VARIABLE, "x")));

    assertTrue(missing.getMessage().contains(DatabaseSettings.URL_VARIABLE));
  }

  @Test
  void fromEnvironment_refusesABlankVariable() {
    assertThrows(IllegalStateException.class, () -> DatabaseSettings.fromEnvironment(Map.of(
        DatabaseSettings.URL_VARIABLE, URL, DatabaseSettings.USER_VARIABLE, " ")));
  }

  @Test
  void toString_neverShowsThePassword() {
    String text = new DatabaseSettings(URL, "brightpath", "secret").toString();

    assertFalse(text.contains("secret"));
    assertTrue(text.contains(URL));
  }

  @Test
  void toDataSource_connectsToTheBrightpathSchema() {
    PGSimpleDataSource dataSource =
        (PGSimpleDataSource) new DatabaseSettings(URL, "brightpath", "secret").toDataSource();

    assertEquals("brightpath", dataSource.getCurrentSchema());
    assertEquals("brightpath", dataSource.getUser());
  }
}
