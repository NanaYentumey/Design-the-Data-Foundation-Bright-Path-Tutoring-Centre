package com.amalitech.brightpath.student;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amalitech.brightpath.TestDatabase;
import com.amalitech.brightpath.error.GuardianChangeRefusedException;
import com.amalitech.brightpath.error.RecordNotFoundException;
import com.amalitech.brightpath.error.ReferentialIntegrityException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class JdbcStudentRepositoryTest {

  private static final int SEEDED_STUDENTS = 7;
  private static final int AGBEKO_FAMILY = 1;
  private static final int OSEI_FAMILY = 4;
  private static final int ABENA_OSEI = 4;
  private static final int NO_SUCH_ID = 9999;
  private static final String COUNT_STUDENTS = "SELECT count(*) FROM student";

  private StudentRepository students;

  @BeforeEach
  void resetDatabase() {
    TestDatabase.resetToSeedData();
    students = new JdbcStudentRepository(TestDatabase.createTransactions());
  }

  @Test
  void create_storesTheStudentAsActive() {
    Student created = students.create(new StudentDetails("Ama Boateng", OSEI_FAMILY));

    assertEquals(created, students.findById(created.id()).orElseThrow());
    assertAll(
        () -> assertEquals("Ama Boateng", created.fullName()),
        () -> assertEquals(OSEI_FAMILY, created.guardianId()),
        () -> assertTrue(created.active()));
  }

  @Test
  void create_storesANameWithAQuoteExactlyAsGiven() {
    Student created = students.create(new StudentDetails("Aoife O'Brien", OSEI_FAMILY));

    assertEquals("Aoife O'Brien", students.findById(created.id()).orElseThrow().fullName());
  }

  @Test
  void create_treatsSqlInANameAsPlainText() {
    String hostileName = "Robert'); DROP TABLE student; --";

    Student created = students.create(new StudentDetails(hostileName, OSEI_FAMILY));

    assertEquals(hostileName, students.findById(created.id()).orElseThrow().fullName());
    assertEquals(SEEDED_STUDENTS + 1, TestDatabase.queryNumber(COUNT_STUDENTS));
  }

  @Test
  void create_refusesAGuardianWhoDoesNotExist() {
    assertThrows(ReferentialIntegrityException.class,
        () -> students.create(new StudentDetails("Ama Boateng", NO_SUCH_ID)));
  }

  @Test
  void findById_isEmptyForAnUnknownId() {
    assertTrue(students.findById(NO_SUCH_ID).isEmpty());
  }

  @Test
  void findAll_returnsEveryStudentOrderedByName() {
    List<String> names = students.findAll().stream().map(Student::fullName).toList();

    assertEquals(List.of("Abena Osei", "Adwoa Frimpong", "Esi Quaye", "Fiifi Tetteh",
        "Kojo Mensah", "Maimuna Iddrisu", "Selorm Agbeko"), names);
  }

  @Test
  void update_changesTheName() {
    Student updated = students.update(ABENA_OSEI, new StudentDetails("Abena A. Osei", OSEI_FAMILY));

    assertEquals(new Student(ABENA_OSEI, "Abena A. Osei", OSEI_FAMILY, true), updated);
    assertEquals(updated, students.findById(ABENA_OSEI).orElseThrow());
  }

  @Test
  void update_movesAStudentWithNoBookingsToAnotherGuardian() {
    Student created = students.create(new StudentDetails("Ama Boateng", OSEI_FAMILY));

    Student moved = students.update(created.id(), new StudentDetails("Ama Boateng", AGBEKO_FAMILY));

    assertEquals(AGBEKO_FAMILY, moved.guardianId());
  }

  @Test
  void update_refusesToMoveABookedStudentToAnotherGuardian() {
    assertThrows(GuardianChangeRefusedException.class,
        () -> students.update(ABENA_OSEI, new StudentDetails("Abena Osei", AGBEKO_FAMILY)));
    assertEquals(OSEI_FAMILY, students.findById(ABENA_OSEI).orElseThrow().guardianId());
  }

  @Test
  void update_reportsAnUnknownStudent() {
    assertThrows(RecordNotFoundException.class,
        () -> students.update(NO_SUCH_ID, new StudentDetails("Nobody", OSEI_FAMILY)));
  }

  @Test
  void update_isRecordedAgainstTheStaffMember() {
    students.update(ABENA_OSEI, new StudentDetails("Abena A. Osei", OSEI_FAMILY));

    assertEquals(1, TestDatabase.queryNumber("""
        SELECT count(*) FROM change_record
        WHERE table_name = 'student' AND action = 'UPDATE'
          AND row_key ->> 'student_id' = ?::text
          AND changed_by = 'staff:' || ?::text""", ABENA_OSEI, TestDatabase.CENTRE_MANAGER));
  }

  @Test
  void deactivate_keepsTheStudentButMarksThemInactive() {
    students.deactivate(ABENA_OSEI);

    assertFalse(students.findById(ABENA_OSEI).orElseThrow().active());
  }

  @Test
  void deactivate_reportsAnUnknownStudent() {
    assertThrows(RecordNotFoundException.class, () -> students.deactivate(NO_SUCH_ID));
  }

  @Test
  void delete_removesAStudentWithNoHistory() {
    Student created = students.create(new StudentDetails("Added By Mistake", OSEI_FAMILY));

    students.delete(created.id());

    assertTrue(students.findById(created.id()).isEmpty());
  }

  @Test
  void delete_refusesAStudentWithHistory() {
    assertThrows(ReferentialIntegrityException.class, () -> students.delete(ABENA_OSEI));
    assertTrue(students.findById(ABENA_OSEI).isPresent());
  }

  @Test
  void delete_reportsAnUnknownStudent() {
    assertThrows(RecordNotFoundException.class, () -> students.delete(NO_SUCH_ID));
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "   "})
  void details_refuseAMissingOrBlankName(String name) {
    assertThrows(IllegalArgumentException.class, () -> new StudentDetails(name, OSEI_FAMILY));
  }
}
