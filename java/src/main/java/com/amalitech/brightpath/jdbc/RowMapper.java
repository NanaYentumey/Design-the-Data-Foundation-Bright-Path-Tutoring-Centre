package com.amalitech.brightpath.jdbc;

import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Turns the current row of a result into a value. It reads the row only: it must not move the
 * result to another row or keep it.
 *
 * @param <T> the value the row becomes
 */
@FunctionalInterface
public interface RowMapper<T> {

  /**
   * Maps the current row.
   *
   * @param row the result, positioned on the row to map
   * @return the value
   * @throws SQLException if a column cannot be read
   */
  T mapRow(ResultSet row) throws SQLException;
}
