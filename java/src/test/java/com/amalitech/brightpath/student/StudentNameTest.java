package com.amalitech.brightpath.student;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class StudentNameTest {

  @ParameterizedTest
  @ValueSource(strings = {"", "   "})
  void studentName_refusesABlankName(String name) {
    IllegalArgumentException refused =
        assertThrows(IllegalArgumentException.class, () -> new StudentName(name));

    assertEquals("A student needs a name", refused.getMessage());
  }

  @Test
  void studentName_refusesAMissingName() {
    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> new StudentName(null));

    assertEquals("name", refused.getMessage());
  }

  @Test
  void studentName_keepsTheNameExactlyAsGiven() {
    assertEquals("Aoife O'Brien", new StudentName("Aoife O'Brien").value());
  }

  @Test
  void newStudent_refusesAMissingName() {
    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> new NewStudent(null, 1));

    assertEquals("name", refused.getMessage());
  }
}
