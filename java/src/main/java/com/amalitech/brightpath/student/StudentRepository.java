package com.amalitech.brightpath.student;

import java.util.List;
import java.util.Optional;

/** Stores and retrieves students. */
public interface StudentRepository {

  /**
   * Adds a student.
   *
   * @param details the new student's details
   * @return the stored student, with its new id
   * @throws com.amalitech.brightpath.error.ReferentialIntegrityException if the guardian does not
   *     exist
   */
  Student create(StudentDetails details);

  /** Returns the student with this id, or an empty result if there is none. */
  Optional<Student> findById(int studentId);

  /** Returns every student, ordered by name. */
  List<Student> findAll();

  /**
   * Changes a student's name or guardian. The guardian is fixed once the student has bookings,
   * because past statements are billed to them.
   *
   * @param studentId the student to change
   * @param details the new details
   * @return the student as now stored
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   * @throws com.amalitech.brightpath.error.GuardianChangeRefusedException if the guardian would
   *     change for a student who has bookings
   */
  Student update(int studentId, StudentDetails details);

  /**
   * Marks a student as no longer active. This is how a student leaves: their history stays.
   *
   * @param studentId the student who is leaving
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   */
  void deactivate(int studentId);

  /**
   * Removes a student added by mistake. Refused once the student has any rate or booking, because
   * history is never deleted; use {@link #deactivate(int)} instead.
   *
   * @param studentId the student to remove
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   * @throws com.amalitech.brightpath.error.ReferentialIntegrityException if the student has
   *     history
   */
  void delete(int studentId);
}
