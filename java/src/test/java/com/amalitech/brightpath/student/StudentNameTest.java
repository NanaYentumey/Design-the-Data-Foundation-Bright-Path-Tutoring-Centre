package com.amalitech.brightpath.student;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class StudentNameTest {

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   "})
  void studentName_refusesAMissingOrBlankName(String name) {
    assertThrows(IllegalArgumentException.class, () -> new StudentName(name));
  }

  @Test
  void studentName_keepsTheNameExactlyAsGiven() {
    assertEquals("Aoife O'Brien", new StudentName("Aoife O'Brien").value());
  }

  @Test
  void newStudent_refusesAMissingName() {
    assertThrows(IllegalArgumentException.class, () -> new NewStudent(null, 1));
  }
}
