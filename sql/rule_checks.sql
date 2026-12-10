-- Self-checking proof that the database enforces the business rules.
-- Each block prints "PASS ..." or stops with "FAIL ...". Everything runs in one transaction that
-- is rolled back at the end, so the data is left exactly as it was.
-- Run after the seed:  psql -v ON_ERROR_STOP=1 -f sql/rule_checks.sql

SET search_path = brightpath, public;
SET client_min_messages = notice;

BEGIN;

-- A helper for these checks only: books a session for one tutor and student.
CREATE FUNCTION pg_temp.book(tutor_name text, student_name text, starts timestamp,
                             minutes int DEFAULT 60, places int DEFAULT 1)
RETURNS int
LANGUAGE plpgsql AS $$
DECLARE
    new_session_id int;
BEGIN
    INSERT INTO brightpath.session (tutor_id, subject_id, starts_at, duration_min, capacity)
    SELECT t.tutor_id, s.subject_id, starts, minutes, places
    FROM brightpath.tutor t, brightpath.subject s
    WHERE t.display_name = tutor_name AND s.name = 'Maths'
    RETURNING session_id INTO new_session_id;

    INSERT INTO brightpath.session_participant (session_id, student_id)
    SELECT new_session_id, student_id FROM brightpath.student WHERE full_name = student_name;
    RETURN new_session_id;
END;
$$;

-- 1. The export's double booking (session 40) is refused.
DO $$
BEGIN
    PERFORM pg_temp.book('Mr Adjei', 'Kojo Mensah', '2025-02-25 13:00');
    RAISE EXCEPTION 'FAIL 1: the double booking from the export was accepted';
EXCEPTION WHEN exclusion_violation THEN
    RAISE NOTICE 'PASS 1: same tutor, same slot is refused';
END $$;

-- 2. A partial overlap (13:30-14:30 against 13:00-14:00) is refused too.
DO $$
BEGIN
    PERFORM pg_temp.book('Mr Adjei', 'Kojo Mensah', '2025-02-25 13:30');
    RAISE EXCEPTION 'FAIL 2: an overlapping booking was accepted';
EXCEPTION WHEN exclusion_violation THEN
    RAISE NOTICE 'PASS 2: an overlapping slot is refused';
END $$;

-- 3. Back-to-back is fine: 14:00 starts exactly when 39 ends.
DO $$
BEGIN
    PERFORM pg_temp.book('Mr Adjei', 'Kojo Mensah', '2025-02-25 14:00');
    RAISE NOTICE 'PASS 3: a back-to-back booking is accepted';
END $$;

-- 4. A different tutor at the same time is fine.
DO $$
BEGIN
    PERFORM pg_temp.book('Ms Owusu', 'Esi Quaye', '2025-02-25 13:00');
    RAISE NOTICE 'PASS 4: another tutor in the same slot is accepted';
END $$;

-- 5. A second student cannot be squeezed into one-to-one session 39.
DO $$
BEGIN
    INSERT INTO session_participant (session_id, student_id)
    SELECT 39, student_id FROM student WHERE full_name = 'Kojo Mensah';
    RAISE EXCEPTION 'FAIL 5: a second student joined a one-to-one session';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'PASS 5: a one-to-one session refuses a second student';
END $$;

-- 6. A group session takes students up to its capacity, and no more.
DO $$
DECLARE
    group_session int := pg_temp.book('Ms Owusu', 'Esi Quaye', '2025-03-03 15:00', 60, 3);
BEGIN
    INSERT INTO session_participant (session_id, student_id)
    SELECT group_session, student_id FROM student WHERE full_name IN ('Fiifi Tetteh', 'Abena Osei');
    RAISE NOTICE 'PASS 6a: a group session of 3 takes 3 students';
    BEGIN
        INSERT INTO session_participant (session_id, student_id)
        SELECT group_session, student_id FROM student WHERE full_name = 'Kojo Mensah';
        RAISE EXCEPTION 'FAIL 6b: a fourth student joined a group of 3';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'PASS 6b: the fourth student is refused';
    END;
    BEGIN
        UPDATE session SET capacity = 2 WHERE session_id = group_session;
        RAISE EXCEPTION 'FAIL 6c: capacity dropped below the students booked';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'PASS 6c: capacity cannot drop below the students booked';
    END;
END $$;

-- 7. Cancelling a session frees the slot: once 39 is cancelled, 40's booking is accepted.
DO $$
BEGIN
    UPDATE session SET status = 'CANCELLED' WHERE session_id = 39;
    PERFORM pg_temp.book('Mr Adjei', 'Kojo Mensah', '2025-02-25 13:00');
    RAISE NOTICE 'PASS 7: a cancelled slot can be rebooked';
END $$;

-- 8. Rate history cannot be edited or deleted; a correction must be a new row.
DO $$
BEGIN
    UPDATE student_rate SET hourly_rate_ghs = 1 WHERE true;
    RAISE EXCEPTION 'FAIL 8a: a past rate was edited';
EXCEPTION WHEN restrict_violation THEN
    RAISE NOTICE 'PASS 8a: past rates cannot be edited';
END $$;

DO $$
BEGIN
    DELETE FROM student_rate WHERE true;
    RAISE EXCEPTION 'FAIL 8b: a past rate was deleted';
EXCEPTION WHEN restrict_violation THEN
    RAISE NOTICE 'PASS 8b: past rates cannot be deleted';
END $$;

-- 9. The audit trail cannot be rewritten.
DO $$
BEGIN
    DELETE FROM change_record WHERE true;
    RAISE EXCEPTION 'FAIL 9: audit entries were deleted';
EXCEPTION WHEN restrict_violation THEN
    RAISE NOTICE 'PASS 9: audit entries cannot be deleted';
END $$;

-- 10. A change made by a named staff member is recorded with who and when.
DO $$
DECLARE
    manager_id int := (SELECT staff_id FROM staff WHERE full_name = 'Centre manager');
    recorded   change_record;
BEGIN
    PERFORM set_config('brightpath.staff_id', manager_id::text, true);
    UPDATE session_participant SET attendance = 'NO_SHOW'
    WHERE session_id = 41;
    SELECT * INTO recorded FROM change_record
    WHERE table_name = 'session_participant' AND row_key ->> 'session_id' = '41'
    ORDER BY change_id DESC LIMIT 1;
    IF recorded.action <> 'UPDATE'
       OR recorded.changed_by <> 'staff:' || manager_id
       OR recorded.old_values ->> 'attendance' <> 'ATTENDED'
       OR recorded.new_values ->> 'attendance' <> 'NO_SHOW' THEN
        RAISE EXCEPTION 'FAIL 10: the change was not recorded correctly: %', row_to_json(recorded);
    END IF;
    RAISE NOTICE 'PASS 10: % changed session 41 attendance at %', recorded.changed_by,
        recorded.changed_at;
    PERFORM set_config('brightpath.staff_id', '', true);
END $$;

-- 11. Naming someone who is not on the staff is refused, so "who" can't be invented.
DO $$
BEGIN
    PERFORM set_config('brightpath.staff_id', '999', true);
    UPDATE session SET duration_min = 45 WHERE session_id = 41;
    RAISE EXCEPTION 'FAIL 11: a change by an unknown staff member was accepted';
EXCEPTION WHEN foreign_key_violation THEN
    PERFORM set_config('brightpath.staff_id', '', true);
    RAISE NOTICE 'PASS 11: an unknown staff member cannot make changes';
END $$;

-- 12. A session cannot be replaced by two different new sessions.
DO $$
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, duration_min, rescheduled_from_id)
    SELECT tutor_id, subject_id, TIMESTAMP '2025-03-10 18:00', 60, 37 FROM session
    WHERE session_id = 37;
    RAISE EXCEPTION 'FAIL 12: session 37 was rescheduled twice';
EXCEPTION WHEN unique_violation THEN
    RAISE NOTICE 'PASS 12: a session is rescheduled into at most one new session';
END $$;

-- 13. A reschedule must point back to an older session, so a chain can never loop.
DO $$
BEGIN
    UPDATE session SET rescheduled_from_id = 38 WHERE session_id = 36;
    RAISE EXCEPTION 'FAIL 13: a reschedule chain was turned into a loop';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'PASS 13: a reschedule chain cannot loop';
END $$;

-- 14. A student with no rate in force cannot be booked, so no lesson drops out of revenue.
DO $$
DECLARE
    new_student int;
BEGIN
    INSERT INTO student (full_name, guardian_id)
    SELECT 'No Rate Yet', guardian_id FROM guardian WHERE full_name = 'Mrs Osei'
    RETURNING student_id INTO new_student;
    BEGIN
        PERFORM pg_temp.book('Ms Owusu', 'No Rate Yet', '2025-03-05 15:00');
        RAISE EXCEPTION 'FAIL 14: a student with no rate was booked';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'PASS 14: a student needs a rate before they can be booked';
    END;
END $$;

-- 15. Who pays is fixed once a student has bookings; past statements cannot be rewritten.
DO $$
BEGIN
    UPDATE student SET guardian_id = (SELECT guardian_id FROM guardian WHERE full_name = 'Mr Agbeko')
    WHERE full_name = 'Abena Osei';
    RAISE EXCEPTION 'FAIL 15: a booked student was moved to another guardian';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'PASS 15: a booked student keeps the guardian their bills went to';
END $$;

ROLLBACK;
