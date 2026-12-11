package com.amalitech.brightpath.student;

import static com.amalitech.brightpath.RefusalAssertions.assertRefusedByDatabase;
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
    Student created = createOseiStudent("Ama Boateng");

    assertEquals(created, students.findById(created.id()).orElseThrow());
    assertAll(
        () -> assertEquals("Ama Boateng", created.fullName()),
        () -> assertEquals(OSEI_FAMILY, created.guardianId()),
        () -> assertTrue(created.active()));
  }

  @Test
  void create_storesANameWithAQuoteExactlyAsGiven() {
    Student created = createOseiStudent("Aoife O'Brien");

    assertEquals("Aoife O'Brien", students.findById(created.id()).orElseThrow().fullName());
  }

  @Test
  void create_treatsSqlInANameAsPlainText() {
    String hostileName = "Robert'); DROP TABLE student; --";

    Student created = createOseiStudent(hostileName);

    assertEquals(hostileName, students.findById(created.id()).orElseThrow().fullName());
    assertEquals(SEEDED_STUDENTS + 1, TestDatabase.queryNumber(COUNT_STUDENTS));
  }

  @Test
  void create_refusesAGuardianWhoDoesNotExist() {
    NewStudent noFamily = new NewStudent(new StudentName("Ama Boateng"), NO_SUCH_ID);

    ReferentialIntegrityException refused =
        assertThrows(ReferentialIntegrityException.class, () -> students.create(noFamily));

    assertRefusedByDatabase(refused, "add student Ama Boateng");
  }

  @Test
  void create_refusesAMissingStudent() {
    NullPointerException refused =
        assertThrows(NullPointerException.class, () -> students.create(null));

    assertEquals("student", refused.getMessage());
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
  void rename_changesOnlyTheName() {
    Student renamed = students.rename(ABENA_OSEI, new StudentName("Abena A. Osei"));

    assertEquals(new Student(ABENA_OSEI, "Abena A. Osei", OSEI_FAMILY, true), renamed);
    assertEquals(renamed, students.findById(ABENA_OSEI).orElseThrow());
  }

  @Test
  void rename_isAllowedForABookedStudent() {
    Student renamed = students.rename(ABENA_OSEI, new StudentName("Abena A. Osei"));

    assertEquals(OSEI_FAMILY, renamed.guardianId());
  }

  @Test
  void rename_reportsAnUnknownStudent() {
    RecordNotFoundException missing = assertThrows(RecordNotFoundException.class,
        () -> students.rename(NO_SUCH_ID, new StudentName("Nobody")));

    assertEquals("Student 9999 does not exist", missing.getMessage());
  }

  @Test
  void rename_isRecordedAgainstTheStaffMember() {
    students.rename(ABENA_OSEI, new StudentName("Abena A. Osei"));

    assertEquals(1, TestDatabase.queryNumber("""
        SELECT count(*) FROM change_record
        WHERE table_name = 'student' AND action = 'UPDATE'
          AND row_key ->> 'student_id' = ?::text
          AND changed_by = 'staff:' || ?::text""", ABENA_OSEI, TestDatabase.CENTRE_MANAGER));
  }

  @Test
  void moveToGuardian_movesAStudentWithNoBookings() {
    Student created = createOseiStudent("Ama Boateng");

    Student moved = students.moveToGuardian(created.id(), AGBEKO_FAMILY);

    assertEquals(new Student(created.id(), "Ama Boateng", AGBEKO_FAMILY, true), moved);
  }

  @Test
  void moveToGuardian_refusesABookedStudent() {
    GuardianChangeRefusedException refused = assertThrows(GuardianChangeRefusedException.class,
        () -> students.moveToGuardian(ABENA_OSEI, AGBEKO_FAMILY));

    assertRefusedByDatabase(refused,
        "move student " + ABENA_OSEI + " to guardian " + AGBEKO_FAMILY);
    assertEquals(OSEI_FAMILY, students.findById(ABENA_OSEI).orElseThrow().guardianId());
  }

  @Test
  void moveToGuardian_refusesAGuardianWhoDoesNotExist() {
    Student created = createOseiStudent("Ama Boateng");

    ReferentialIntegrityException refused = assertThrows(ReferentialIntegrityException.class,
        () -> students.moveToGuardian(created.id(), NO_SUCH_ID));

    assertRefusedByDatabase(refused,
        "move student " + created.id() + " to guardian " + NO_SUCH_ID);
  }

  @Test
  void moveToGuardian_reportsAnUnknownStudent() {
    RecordNotFoundException missing = assertThrows(RecordNotFoundException.class,
        () -> students.moveToGuardian(NO_SUCH_ID, AGBEKO_FAMILY));

    assertEquals("Student 9999 does not exist", missing.getMessage());
  }

  @Test
  void deactivate_keepsTheStudentButMarksThemInactive() {
    students.deactivate(ABENA_OSEI);

    assertFalse(students.findById(ABENA_OSEI).orElseThrow().active());
  }

  @Test
  void deactivate_reportsAnUnknownStudent() {
    RecordNotFoundException missing =
        assertThrows(RecordNotFoundException.class, () -> students.deactivate(NO_SUCH_ID));

    assertEquals("Student 9999 does not exist", missing.getMessage());
  }

  @Test
  void deleteAddedInError_removesAStudentWithNoHistory() {
    Student created = createOseiStudent("Added By Mistake");

    students.deleteAddedInError(created.id());

    assertTrue(students.findById(created.id()).isEmpty());
  }

  @Test
  void deleteAddedInError_refusesAStudentWithHistory() {
    ReferentialIntegrityException refused = assertThrows(ReferentialIntegrityException.class,
        () -> students.deleteAddedInError(ABENA_OSEI));

    assertRefusedByDatabase(refused, "delete student " + ABENA_OSEI);
    assertTrue(students.findById(ABENA_OSEI).isPresent());
  }

  @Test
  void deleteAddedInError_reportsAnUnknownStudent() {
    RecordNotFoundException missing = assertThrows(RecordNotFoundException.class,
        () -> students.deleteAddedInError(NO_SUCH_ID));

    assertEquals("Student 9999 does not exist", missing.getMessage());
  }

  private Student createOseiStudent(String fullName) {
    return students.create(new NewStudent(new StudentName(fullName), OSEI_FAMILY));
  }
}
