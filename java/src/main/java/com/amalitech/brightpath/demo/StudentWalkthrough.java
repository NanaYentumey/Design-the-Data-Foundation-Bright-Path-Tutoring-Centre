package com.amalitech.brightpath.demo;

import com.amalitech.brightpath.error.ReferentialIntegrityException;
import com.amalitech.brightpath.student.NewStudent;
import com.amalitech.brightpath.student.Student;
import com.amalitech.brightpath.student.StudentName;
import com.amalitech.brightpath.student.StudentRepository;
import java.util.List;
import java.util.Objects;

/**
 * Shows create, read, update and delete for students, including a name with a quote in it, and
 * the database refusing to delete a student who has history.
 */
public final class StudentWalkthrough {

  private final StudentRepository students;
  private final ConsoleReport report;

  /**
   * Creates the walkthrough.
   *
   * @param students where students are stored
   * @param report where the walkthrough is printed
   */
  public StudentWalkthrough(StudentRepository students, ConsoleReport report) {
    this.students = Objects.requireNonNull(students, "students");
    this.report = Objects.requireNonNull(report, "report");
  }

  /** Runs the student section. It removes the student it adds, so it can be run again. */
  public void runWalkthrough() {
    report.printHeading("Students: create, read, update, delete");
    List<Student> everyone = students.findAll();
    report.printLine("There are %d students; the first is %s", everyone.size(),
        everyone.getFirst());
    showCreateReadUpdateDelete(everyone.getFirst().guardianId());
    showDeleteRefusedForStudentWithHistory(everyone.getFirst());
  }

  private void showCreateReadUpdateDelete(int guardianId) {
    Student created =
        students.create(new NewStudent(new StudentName("Aoife O'Brien"), guardianId));
    report.printLine("Created %s (the quote in the name is safe: it is a parameter)", created);
    report.printLine("Read it back: %s", students.findById(created.id()).orElseThrow());
    StudentName newName = new StudentName("Aoife O'Brien-Mensah");
    report.printLine("Updated: %s", students.rename(created.id(), newName));
    students.deleteAddedInError(created.id());
    report.printLine("Deleted; finding it again gives %s", students.findById(created.id()));
  }

  private void showDeleteRefusedForStudentWithHistory(Student withHistory) {
    report.showExpectedRefusal("Delete " + withHistory.fullName() + ", who has sessions",
        ReferentialIntegrityException.class, () -> students.deleteAddedInError(withHistory.id()));
  }
}
