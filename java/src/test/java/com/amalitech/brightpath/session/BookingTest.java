package com.amalitech.brightpath.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class BookingTest {

  private static final LocalDateTime START = LocalDateTime.of(2025, 3, 4, 16, 0);
  private static final Slot SLOT = new Slot(1, 1, START, 60);

  @Test
  void slot_refusesAMissingStartTime() {
    assertThrows(IllegalArgumentException.class, () -> new Slot(1, 1, null, 60));
  }

  @Test
  void slot_refusesANonPositiveLength() {
    assertThrows(IllegalArgumentException.class, () -> new Slot(1, 1, START, 0));
  }

  @Test
  void slot_movedToKeepsEverythingButTheStart() {
    assertEquals(new Slot(1, 1, START.plusDays(1), 60), SLOT.movedTo(START.plusDays(1)));
  }

  @Test
  void booking_refusesAMissingSlot() {
    assertThrows(IllegalArgumentException.class, () -> new Booking(null, 1, List.of(1)));
  }

  @Test
  void booking_refusesACapacityBelowOne() {
    assertThrows(IllegalArgumentException.class, () -> new Booking(SLOT, 0, List.of(1)));
  }

  @Test
  void booking_refusesNoStudents() {
    assertThrows(IllegalArgumentException.class, () -> new Booking(SLOT, 1, List.of()));
    assertThrows(IllegalArgumentException.class, () -> new Booking(SLOT, 1, null));
  }

  @Test
  void booking_keepsItsOwnCopyOfTheStudents() {
    List<Integer> students = new ArrayList<>(List.of(1));
    Booking booking = new Booking(SLOT, 2, students);

    students.add(2);

    assertEquals(List.of(1), booking.studentIds());
  }

  @Test
  void oneToOne_hasCapacityOneAndOneStudent() {
    assertEquals(new Booking(SLOT, 1, List.of(7)), Booking.oneToOne(SLOT, 7));
  }

  @Test
  void session_reportsTheSessionItReplaced() {
    Session moved = new Session(2, SLOT, 1, SessionStatus.SCHEDULED, 1, List.of());

    assertEquals(1, moved.replacedSession().orElseThrow());
  }
}
