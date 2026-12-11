package com.amalitech.brightpath.config;

/**
 * Thrown when a setting the program needs has not been set. Set the environment variable the
 * message names, as the README describes, and run the program again.
 */
public final class MissingSettingException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param variable the environment variable that is missing or blank
   */
  public MissingSettingException(String variable) {
    super("Set the environment variable " + variable + " (see README: running the Java layer)");
  }
}
