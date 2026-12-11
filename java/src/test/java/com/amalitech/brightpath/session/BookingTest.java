package com.amalitech.brightpath.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class BookingTest {

  private static final LocalDateTime START = LocalDateTime.of(2025, 3, 4, 16, 0);
  private static final int ONE_HOUR = 60;
  private static final Slot SLOT = new Slot(1, 1, START, ONE_HOUR);
  private static final int STUDENT = 7;

  @Test
  void slot_refusesAMissingStartTime() {
    assertThrows(IllegalArgumentException.class, () -> new Slot(1, 1, null, ONE_HOUR));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, -1, Slot.MAX_DURATION_MINUTES + 1})
  void slot_refusesALengthOutsideOneMinuteToAWorkingDay(int minutes) {
    assertThrows(IllegalArgumentException.class, () -> new Slot(1, 1, START, minutes));
  }

  @Test
  void slot_acceptsAWholeWorkingDay() {
    assertEquals(Slot.MAX_DURATION_MINUTES,
        new Slot(1, 1, START, Slot.MAX_DURATION_MINUTES).durationMinutes());
  }

  @Test
  void copyWithStart_keepsEverythingButTheStart() {
    assertEquals(new Slot(1, 1, START.plusDays(1), ONE_HOUR),
        SLOT.copyWithStart(START.plusDays(1)));
  }

  @Test
  void booking_refusesAMissingSlot() {
    assertThrows(IllegalArgumentException.class, () -> new Booking(null, 1, List.of(STUDENT)));
  }

  @Test
  void booking_refusesACapacityBelowOne() {
    assertThrows(IllegalArgumentException.class, () -> new Booking(SLOT, 0, List.of(STUDENT)));
  }

  @ParameterizedTest
  @NullAndEmptySource
  void booking_refusesNoStudents(List<Integer> studentIds) {
    assertThrows(IllegalArgumentException.class, () -> new Booking(SLOT, 1, studentIds));
  }

  @Test
  void booking_keepsItsOwnCopyOfTheStudents() {
    List<Integer> studentIds = new ArrayList<>(List.of(STUDENT));
    Booking booking = new Booking(SLOT, 2, studentIds);

    studentIds.add(STUDENT + 1);

    assertEquals(List.of(STUDENT), booking.studentIds());
  }

  @Test
  void createOneToOne_hasCapacityOneAndOneStudent() {
    assertEquals(new Booking(SLOT, 1, List.of(STUDENT)), Booking.createOneToOne(SLOT, STUDENT));
  }
}
