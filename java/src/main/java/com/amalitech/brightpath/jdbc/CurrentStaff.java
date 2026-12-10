package com.amalitech.brightpath.jdbc;

/** Supplies the staff member on whose behalf the database is being changed. */
@FunctionalInterface
public interface CurrentStaff {

  /** Returns the id of the acting staff member, as stored in the {@code staff} table. */
  int staffId();
}
