-- Bright Path Tutoring Centre: seed data, cleaned from the CSV exports in data/.
-- Run after 02_audit.sql. Decisions applied here are recorded in MODEL.md (ambiguity log):
--   * session 40 is left out: it double-books Mr Adjei with session 39 at 2025-02-25 13:00;
--   * each export status is split into a session status and a participant attendance;
--   * students with no logged rate change start on their export rate from 2025-01-01;
--   * the rate log's old rate is checked against the history, not stored.
-- Session numbers are kept from the export so every row can be traced back to it.

SET search_path = brightpath, public;

BEGIN;

INSERT INTO staff (full_name, role) VALUES ('Centre manager', 'Centre manager');

-- One row per family. The export spells one address two ways; lower case is kept.
INSERT INTO guardian (full_name, phone, email) VALUES
    ('Mr Agbeko', '0277770006', 'agbeko.g@example.com'),
    ('Mrs Quaye', '0244880007', 'quaye.g@example.com'),
    ('Mr Mensah', '0201110002', 'mensah.g@example.com'),
    ('Mrs Osei', '0209990003', 'osei.g@example.com'),
    ('Mrs Iddrisu', '0246660005', 'iddrisu.g@example.com'),
    ('Mrs Frimpong', '0244555001', 'frimpong.g@example.com'),
    ('Mr Tetteh', '0559990004', 'tetteh.g@example.com');

INSERT INTO student (full_name, guardian_id)
SELECT v.full_name, g.guardian_id
FROM (VALUES
    ('Selorm Agbeko', 'agbeko.g@example.com'),
    ('Esi Quaye', 'quaye.g@example.com'),
    ('Kojo Mensah', 'mensah.g@example.com'),
    ('Abena Osei', 'osei.g@example.com'),
    ('Maimuna Iddrisu', 'iddrisu.g@example.com'),
    ('Adwoa Frimpong', 'frimpong.g@example.com'),
    ('Fiifi Tetteh', 'tetteh.g@example.com')
) AS v (full_name, guardian_email)
JOIN guardian g ON lower(g.email) = v.guardian_email;

INSERT INTO tutor (display_name) VALUES
    ('Mr Adjei'),
    ('Ms Bonsu'),
    ('Mr Tetteh'),
    ('Ms Owusu');

INSERT INTO subject (name) VALUES
    ('Maths'),
    ('Science'),
    ('English'),
    ('French');

-- tutors.csv "subjects" held a list in one cell; one row per tutor and subject here.
INSERT INTO tutor_subject (tutor_id, subject_id)
SELECT t.tutor_id, s.subject_id
FROM (VALUES
    ('Mr Adjei', 'Maths'),
    ('Mr Adjei', 'Science'),
    ('Ms Bonsu', 'English'),
    ('Ms Bonsu', 'French'),
    ('Mr Tetteh', 'Science'),
    ('Mr Tetteh', 'Maths'),
    ('Ms Owusu', 'French'),
    ('Ms Owusu', 'English')
) AS v (tutor, subject)
JOIN tutor t ON t.display_name = v.tutor
JOIN subject s ON s.name = v.subject;

-- The export's rate column is each student's current rate. The history comes from the rate
-- log; students with no logged change keep their export rate from the starting date. When
-- the existing rows were recorded is unknown, so the effective date stands in for it.
INSERT INTO student_rate (student_id, effective_from, hourly_rate_ghs, recorded_by, recorded_at)
SELECT st.student_id, v.effective_from::date, v.rate, sf.staff_id, v.recorded_at::timestamptz
FROM (VALUES
    ('Selorm Agbeko', '2025-01-01', 80.00, '2025-01-01'),
    ('Esi Quaye', '2025-01-01', 60.00, '2025-01-01'),
    ('Kojo Mensah', '2025-01-01', 60.00, '2025-01-01'),
    ('Kojo Mensah', '2025-02-15', 70.00, '2025-02-15'),
    ('Abena Osei', '2025-01-01', 50.00, '2025-01-01'),
    ('Abena Osei', '2025-02-15', 60.00, '2025-02-15'),
    ('Maimuna Iddrisu', '2025-01-01', 60.00, '2025-01-01'),
    ('Adwoa Frimpong', '2025-01-01', 80.00, '2025-01-01'),
    ('Fiifi Tetteh', '2025-01-01', 60.00, '2025-01-01')
) AS v (student, effective_from, rate, recorded_at)
JOIN student st ON st.full_name = v.student
JOIN staff sf ON sf.full_name = 'Centre manager';

INSERT INTO session (session_id, tutor_id, subject_id, starts_at, duration_min, status,
                     rescheduled_from_id)
SELECT v.session_id, t.tutor_id, s.subject_id, v.starts_at::timestamp, v.duration_min, v.status,
       v.rescheduled_from_id
FROM (VALUES
    (1, 'Mr Adjei', 'Science', '2025-02-03 16:00', 60, 'COMPLETED', NULL::int),
    (2, 'Mr Tetteh', 'English', '2025-02-04 15:00', 60, 'COMPLETED', NULL),
    (3, 'Mr Adjei', 'Science', '2025-02-04 16:00', 60, 'COMPLETED', NULL),
    (4, 'Mr Tetteh', 'English', '2025-02-04 17:00', 60, 'COMPLETED', NULL),
    (5, 'Ms Bonsu', 'Science', '2025-02-05 15:00', 60, 'COMPLETED', NULL),
    (6, 'Ms Bonsu', 'English', '2025-02-05 16:00', 60, 'COMPLETED', NULL),
    (7, 'Ms Bonsu', 'French', '2025-02-05 17:00', 60, 'COMPLETED', NULL),
    (8, 'Mr Adjei', 'English', '2025-02-06 16:00', 60, 'COMPLETED', NULL),
    (9, 'Ms Bonsu', 'French', '2025-02-06 17:00', 60, 'COMPLETED', NULL),
    (10, 'Mr Adjei', 'Science', '2025-02-07 16:00', 60, 'COMPLETED', NULL),
    (11, 'Mr Adjei', 'Maths', '2025-02-07 17:00', 60, 'COMPLETED', NULL),
    (12, 'Mr Tetteh', 'English', '2025-02-10 15:00', 60, 'COMPLETED', NULL),
    (13, 'Mr Tetteh', 'French', '2025-02-11 15:00', 60, 'COMPLETED', NULL),
    (14, 'Mr Tetteh', 'English', '2025-02-11 16:00', 60, 'COMPLETED', NULL),
    (15, 'Mr Tetteh', 'French', '2025-02-11 17:00', 60, 'CANCELLED', NULL),
    (16, 'Mr Tetteh', 'French', '2025-02-12 15:00', 60, 'COMPLETED', NULL),
    (17, 'Ms Bonsu', 'Science', '2025-02-12 16:00', 60, 'COMPLETED', NULL),
    (18, 'Mr Tetteh', 'Science', '2025-02-12 17:00', 60, 'COMPLETED', NULL),
    (19, 'Mr Adjei', 'French', '2025-02-14 15:00', 60, 'COMPLETED', NULL),
    (20, 'Mr Tetteh', 'Science', '2025-02-17 16:00', 60, 'COMPLETED', NULL),
    (21, 'Ms Bonsu', 'English', '2025-02-18 17:00', 60, 'COMPLETED', NULL),
    (22, 'Mr Tetteh', 'English', '2025-02-19 15:00', 60, 'COMPLETED', NULL),
    (23, 'Mr Adjei', 'French', '2025-02-19 17:00', 60, 'COMPLETED', NULL),
    (24, 'Mr Adjei', 'Maths', '2025-02-20 15:00', 60, 'COMPLETED', NULL),
    (25, 'Ms Bonsu', 'Science', '2025-02-20 16:00', 60, 'COMPLETED', NULL),
    (26, 'Mr Adjei', 'English', '2025-02-21 16:00', 60, 'COMPLETED', NULL),
    (27, 'Mr Adjei', 'Science', '2025-02-24 15:00', 60, 'COMPLETED', NULL),
    (28, 'Mr Adjei', 'English', '2025-02-24 17:00', 60, 'COMPLETED', NULL),
    (29, 'Mr Adjei', 'English', '2025-02-25 16:00', 60, 'COMPLETED', NULL),
    (30, 'Mr Tetteh', 'Maths', '2025-02-26 16:00', 60, 'COMPLETED', NULL),
    (31, 'Mr Tetteh', 'Maths', '2025-02-27 15:00', 60, 'COMPLETED', NULL),
    (32, 'Mr Adjei', 'French', '2025-02-27 17:00', 60, 'COMPLETED', NULL),
    (33, 'Ms Bonsu', 'English', '2025-02-04 14:00', 60, 'COMPLETED', NULL),
    (34, 'Ms Bonsu', 'English', '2025-02-11 14:00', 60, 'CANCELLED', NULL),
    (35, 'Ms Bonsu', 'English', '2025-02-18 14:00', 60, 'COMPLETED', NULL),
    (36, 'Mr Tetteh', 'Science', '2025-02-12 18:00', 60, 'RESCHEDULED', NULL),
    (37, 'Mr Tetteh', 'Science', '2025-02-13 18:00', 60, 'RESCHEDULED', 36),
    (38, 'Mr Tetteh', 'Science', '2025-02-19 18:00', 60, 'COMPLETED', 37),
    (39, 'Mr Adjei', 'Maths', '2025-02-25 13:00', 60, 'COMPLETED', NULL),
    (41, 'Ms Bonsu', 'French', '2025-02-26 14:00', 60, 'COMPLETED', NULL)
) AS v (session_id, tutor, subject, starts_at, duration_min, status, rescheduled_from_id)
JOIN tutor t ON t.display_name = v.tutor
JOIN subject s ON s.name = v.subject;

SELECT setval(pg_get_serial_sequence('brightpath.session', 'session_id'),
              (SELECT max(session_id) FROM session));

INSERT INTO session_participant (session_id, student_id, attendance)
SELECT v.session_id, st.student_id, v.attendance
FROM (VALUES
    (1, 'Selorm Agbeko', 'ATTENDED'),
    (2, 'Esi Quaye', 'ATTENDED'),
    (3, 'Kojo Mensah', 'ATTENDED'),
    (4, 'Selorm Agbeko', 'ATTENDED'),
    (5, 'Selorm Agbeko', 'ATTENDED'),
    (6, 'Abena Osei', 'ATTENDED'),
    (7, 'Maimuna Iddrisu', 'ATTENDED'),
    (8, 'Esi Quaye', 'ATTENDED'),
    (9, 'Kojo Mensah', 'ATTENDED'),
    (10, 'Adwoa Frimpong', 'ATTENDED'),
    (11, 'Esi Quaye', 'ATTENDED'),
    (12, 'Abena Osei', 'ATTENDED'),
    (13, 'Fiifi Tetteh', 'ATTENDED'),
    (14, 'Abena Osei', 'ATTENDED'),
    (15, 'Selorm Agbeko', 'CANCELLED'),
    (16, 'Selorm Agbeko', 'ATTENDED'),
    (17, 'Adwoa Frimpong', 'ATTENDED'),
    (18, 'Fiifi Tetteh', 'ATTENDED'),
    (19, 'Esi Quaye', 'ATTENDED'),
    (20, 'Maimuna Iddrisu', 'ATTENDED'),
    (21, 'Selorm Agbeko', 'ATTENDED'),
    (22, 'Abena Osei', 'ATTENDED'),
    (23, 'Abena Osei', 'NO_SHOW'),
    (24, 'Kojo Mensah', 'ATTENDED'),
    (25, 'Kojo Mensah', 'NO_SHOW'),
    (26, 'Fiifi Tetteh', 'ATTENDED'),
    (27, 'Abena Osei', 'ATTENDED'),
    (28, 'Adwoa Frimpong', 'ATTENDED'),
    (29, 'Kojo Mensah', 'ATTENDED'),
    (30, 'Maimuna Iddrisu', 'ATTENDED'),
    (31, 'Kojo Mensah', 'ATTENDED'),
    (32, 'Abena Osei', 'ATTENDED'),
    (33, 'Selorm Agbeko', 'NO_SHOW'),
    (34, 'Selorm Agbeko', 'CANCELLED'),
    (35, 'Selorm Agbeko', 'NO_SHOW'),
    (36, 'Abena Osei', 'BOOKED'),
    (37, 'Abena Osei', 'BOOKED'),
    (38, 'Abena Osei', 'ATTENDED'),
    (39, 'Adwoa Frimpong', 'ATTENDED'),
    (41, 'Fiifi Tetteh', 'ATTENDED')
) AS v (session_id, student, attendance)
JOIN student st ON st.full_name = v.student;

-- Notes are dated at the end of their session; the export has no writing time.
INSERT INTO progress_note (session_id, student_id, body, written_at)
SELECT v.session_id, st.student_id, v.body,
       (se.starts_at + se.duration_min * interval '1 minute') AT TIME ZONE 'Africa/Accra'
FROM (VALUES
    (2, 'Esi Quaye', 'Fractions now solid; start decimals next week.'),
    (4, 'Selorm Agbeko', 'Fractions now solid; start decimals next week.'),
    (5, 'Selorm Agbeko', 'Struggled with essay structure.'),
    (6, 'Abena Osei', 'Struggled with essay structure.'),
    (7, 'Maimuna Iddrisu', 'Struggled with essay structure.'),
    (8, 'Esi Quaye', 'Struggled with essay structure.'),
    (9, 'Kojo Mensah', 'Needs more practice reading aloud.'),
    (12, 'Abena Osei', 'Needs more practice reading aloud.'),
    (13, 'Fiifi Tetteh', 'Needs more practice reading aloud.'),
    (14, 'Abena Osei', 'Struggled with essay structure.'),
    (16, 'Selorm Agbeko', 'Excellent progress, ahead of the class.'),
    (17, 'Adwoa Frimpong', 'Fractions now solid; start decimals next week.'),
    (18, 'Fiifi Tetteh', 'Fractions now solid; start decimals next week.'),
    (19, 'Esi Quaye', 'Struggled with essay structure.'),
    (20, 'Maimuna Iddrisu', 'Needs more practice reading aloud.'),
    (24, 'Kojo Mensah', 'Excellent progress, ahead of the class.'),
    (27, 'Abena Osei', 'Excellent progress, ahead of the class.'),
    (28, 'Adwoa Frimpong', 'Struggled with essay structure.'),
    (29, 'Kojo Mensah', 'Needs more practice reading aloud.'),
    (32, 'Abena Osei', 'Excellent progress, ahead of the class.')
) AS v (session_id, student, body)
JOIN student st ON st.full_name = v.student
JOIN session se ON se.session_id = v.session_id;

-- Self-checks: the load fails loudly instead of leaving quietly wrong data.
DO $$
BEGIN
    IF (SELECT count(*) FROM session) <> 40
       OR (SELECT count(*) FROM session_participant) <> 40
       OR (SELECT count(*) FROM student) <> 7
       OR (SELECT count(*) FROM tutor) <> 4
       OR (SELECT count(*) FROM progress_note) <> 20 THEN
        RAISE EXCEPTION 'Seed row counts do not match the cleaned export';
    END IF;

    -- Every booking must have a rate in force on its session date, or revenue drops silently.
    IF EXISTS (
        SELECT 1
        FROM session_participant sp
        JOIN session se ON se.session_id = sp.session_id
        WHERE NOT EXISTS (
            SELECT 1 FROM student_rate r
            WHERE r.student_id = sp.student_id
              AND r.effective_from <= se.starts_at::date)
    ) THEN
        RAISE EXCEPTION 'A booking has no rate in force on its session date';
    END IF;

    -- The rate log's old rate must be the rate in force the day before each change.
    IF EXISTS (
        SELECT 1
        FROM (VALUES
            ('Kojo Mensah', 60.00, 70.00, '2025-02-15'),
            ('Abena Osei', 50.00, 60.00, '2025-02-15')
        ) AS log (student, old_rate, new_rate, effective_from)
        JOIN student st ON st.full_name = log.student
        WHERE log.old_rate IS DISTINCT FROM (
                  SELECT r.hourly_rate_ghs FROM student_rate r
                  WHERE r.student_id = st.student_id
                    AND r.effective_from < log.effective_from::date
                  ORDER BY r.effective_from DESC LIMIT 1)
           OR log.new_rate IS DISTINCT FROM (
                  SELECT r.hourly_rate_ghs FROM student_rate r
                  WHERE r.student_id = st.student_id
                    AND r.effective_from = log.effective_from::date)
    ) THEN
        RAISE EXCEPTION 'The rate log does not match the rate history';
    END IF;
END;
$$;

COMMIT;
