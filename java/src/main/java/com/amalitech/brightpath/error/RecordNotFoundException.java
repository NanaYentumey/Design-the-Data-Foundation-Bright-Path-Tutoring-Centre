package com.amalitech.brightpath.error;

/** Thrown when no record has the given id. Check the id; the record may never have existed. */
public class RecordNotFoundException extends DataAccessException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param recordType what was looked for, for example "Student"
   * @param id the id that matched nothing
   */
  public RecordNotFoundException(String recordType, int id) {
    super(recordType + " " + id + " does not exist", null);
  }
}
