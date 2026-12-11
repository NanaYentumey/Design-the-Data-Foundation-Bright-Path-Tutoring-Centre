package com.amalitech.brightpath.student;

import java.util.List;
import java.util.Optional;

/**
 * Stores and retrieves students. Each change is its own operation, with its own rules: a rename is
 * always allowed, a guardian change is not once the student has bookings, and a student who has
 * history leaves by being deactivated, never deleted.
 */
public interface StudentRepository {

  /**
   * Adds a student.
   *
   * @param student the new student
   * @return the stored student, with its new id
   * @throws com.amalitech.brightpath.error.ReferentialIntegrityException if the guardian does not
   *     exist
   */
  Student create(NewStudent student);

  /** Returns the student with this id, or an empty result if there is none. */
  Optional<Student> findById(int studentId);

  /** Returns every student, active or not, ordered by name. */
  List<Student> findAll();

  /**
   * Changes a student's name.
   *
   * @param studentId the student to rename
   * @param newName the name to use from now on
   * @return the student as now stored
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   */
  Student rename(int studentId, StudentName newName);

  /**
   * Moves a student to another guardian, who is billed from now on. Refused once the student has
   * bookings, because their past statements are billed to the current guardian.
   *
   * @param studentId the student to move
   * @param guardianId the guardian to bill from now on
   * @return the student as now stored
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   * @throws com.amalitech.brightpath.error.GuardianChangeRefusedException if the student has
   *     bookings
   * @throws com.amalitech.brightpath.error.ReferentialIntegrityException if the guardian does not
   *     exist
   */
  Student moveToGuardian(int studentId, int guardianId);

  /**
   * Marks a student as no longer active. This is how a student leaves: their history stays.
   *
   * @param studentId the student who is leaving
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   */
  void deactivate(int studentId);

  /**
   * Removes a student who was added by mistake. Refused once the student has any rate or
   * booking, because history is never deleted; a student who leaves is
   * {@linkplain #deactivate(int) deactivated} instead.
   *
   * @param studentId the student added by mistake
   * @throws com.amalitech.brightpath.error.RecordNotFoundException if there is no such student
   * @throws com.amalitech.brightpath.error.ReferentialIntegrityException if the student has
   *     history
   */
  void deleteAddedInError(int studentId);
}
