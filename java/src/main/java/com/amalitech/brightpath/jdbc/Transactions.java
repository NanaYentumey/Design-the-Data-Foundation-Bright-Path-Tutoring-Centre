package com.amalitech.brightpath.jdbc;

/** Runs database work in one transaction: all of it is stored, or none of it. */
public interface Transactions {

  /**
   * Runs the work in a new transaction.
   *
   * @param purpose what the work does, used in error messages, for example "book a session"
   * @param work the work
   * @param <T> the result of the work
   * @return the result
   * @throws com.amalitech.brightpath.error.DataAccessException if the database refuses the work;
   *     exceptions the work throws itself reach the caller unchanged
   */
  <T> T runInTransaction(String purpose, SqlWork<T> work);
}
