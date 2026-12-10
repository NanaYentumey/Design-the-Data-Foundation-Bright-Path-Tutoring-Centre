package com.amalitech.brightpath.session;

/**
 * One student booked into a session.
 *
 * @param studentId the student
 * @param attendance what the student did about the session
 */
public record Participant(int studentId, Attendance attendance) {}
