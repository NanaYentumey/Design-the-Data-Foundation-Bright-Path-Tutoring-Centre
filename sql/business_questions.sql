-- Bright Path Tutoring Centre: answers to BUSINESS_QUESTIONS.md.
-- Today is 2025-02-28, so "last month" is February 2025. Each query names its period once, in a
-- CTE, instead of repeating dates. Expected results (checked independently against the CSV
-- exports, with session 40 left out) are in the comment above each query.

SET search_path = brightpath, public;

-- Q1. Counts each tutor's delivered sessions in February, starting from every tutor so that a
--     tutor with none still appears with 0.
--     Delivered = COMPLETED with at least one student who attended (a no-show is not delivered).
--     The period and status filters sit in the ON clause: in WHERE they would drop Ms Owusu.
--     Expected: Mr Adjei 13, Mr Tetteh 12, Ms Bonsu 7, Ms Owusu 0.
WITH period AS (
    SELECT DATE '2025-02-01' AS starts_on, DATE '2025-03-01' AS ends_before
)
SELECT t.display_name           AS tutor,
       count(delivered.session_id) AS sessions_delivered
FROM tutor t
CROSS JOIN period p
LEFT JOIN session delivered
       ON delivered.tutor_id = t.tutor_id
      AND delivered.status = 'COMPLETED'
      AND delivered.starts_at >= p.starts_on
      AND delivered.starts_at < p.ends_before
      AND EXISTS (SELECT 1
                  FROM session_participant sp
                  WHERE sp.session_id = delivered.session_id
                    AND sp.attendance = 'ATTENDED')
GROUP BY t.tutor_id, t.display_name
ORDER BY sessions_delivered DESC, tutor;

-- Q2. Totals February revenue by subject: each attended student in a completed session, charged
--     at the rate in force on the session date, for the session's length.
--     One row per attended student before the SUM; the rate view matches exactly one rate per
--     date, so nothing is counted twice.
--     Expected: English 700.00, Science 620.00, French 440.00, Maths 340.00.
WITH period AS (
    SELECT DATE '2025-02-01' AS starts_on, DATE '2025-03-01' AS ends_before
),
billed_attendance AS (
    SELECT se.subject_id,
           rate.hourly_rate_ghs * se.duration_min / 60.0 AS amount_ghs
    FROM session se
    CROSS JOIN period p
    JOIN session_participant sp
      ON sp.session_id = se.session_id
     AND sp.attendance = 'ATTENDED'
    JOIN student_rate_period rate
      ON rate.student_id = sp.student_id
     AND se.starts_at::date >= rate.valid_from
     AND (rate.valid_until IS NULL OR se.starts_at::date < rate.valid_until)
    WHERE se.status = 'COMPLETED'
      AND se.starts_at >= p.starts_on
      AND se.starts_at < p.ends_before
)
SELECT su.name                          AS subject,
       sum(b.amount_ghs)::numeric(10, 2) AS revenue_ghs,
       count(*)                         AS billed_sessions
FROM billed_attendance b
JOIN subject su ON su.subject_id = b.subject_id
GROUP BY su.subject_id, su.name
ORDER BY revenue_ghs DESC, subject;

-- Q3. Lists students with two or more February sessions they cancelled or missed (no-show).
--     Rescheduled sessions are not counted: the student still took the lesson later.
--     Expected: Selorm Agbeko, 2 no-shows + 2 cancellations = 4. Nobody else reaches 2.
WITH period AS (
    SELECT DATE '2025-02-01' AS starts_on, DATE '2025-03-01' AS ends_before
)
SELECT st.full_name                                     AS student,
       count(*) FILTER (WHERE sp.attendance = 'NO_SHOW')   AS no_shows,
       count(*) FILTER (WHERE sp.attendance = 'CANCELLED') AS cancellations,
       count(*)                                         AS missed_total
FROM session_participant sp
JOIN session se ON se.session_id = sp.session_id
JOIN student st ON st.student_id = sp.student_id
CROSS JOIN period p
WHERE sp.attendance IN ('NO_SHOW', 'CANCELLED')
  AND se.starts_at >= p.starts_on
  AND se.starts_at < p.ends_before
GROUP BY st.student_id, st.full_name
HAVING count(*) >= 2
ORDER BY missed_total DESC, student;

-- Q4. Rebuilds the full history of Abena Osei's Science session that took place on 2025-02-19:
--     walks back through every session it replaced, oldest first, with the rate in force on each
--     date and the amount charged for the one that took place.
--     Expected: 36 (12 Feb 18:00, RESCHEDULED, rate 50) -> 37 (13 Feb 18:00, RESCHEDULED, 50)
--               -> 38 (19 Feb 18:00, COMPLETED, 60, charged 60.00). Mr Tetteh throughout.
--     The rate rose from 50 to 60 on 15 Feb, between the first booking and the lesson: that is
--     why the bill shows 60.
WITH RECURSIVE chain AS (
    SELECT se.session_id, se.rescheduled_from_id, 0 AS steps_back
    FROM session se
    JOIN session_participant sp ON sp.session_id = se.session_id
    JOIN student st ON st.student_id = sp.student_id
    JOIN subject su ON su.subject_id = se.subject_id
    WHERE st.full_name = 'Abena Osei'
      AND su.name = 'Science'
      AND se.starts_at::date = DATE '2025-02-19'
      AND se.status = 'COMPLETED'
    UNION ALL
    SELECT replaced.session_id, replaced.rescheduled_from_id, c.steps_back + 1
    FROM chain c
    JOIN session replaced ON replaced.session_id = c.rescheduled_from_id
)
SELECT row_number() OVER (ORDER BY c.steps_back DESC) AS step,
       se.session_id,
       se.starts_at,
       se.status,
       t.display_name                                  AS tutor,
       sp.attendance,
       rate.hourly_rate_ghs                            AS rate_in_force_ghs,
       CASE WHEN se.status = 'COMPLETED' AND sp.attendance = 'ATTENDED'
            THEN (rate.hourly_rate_ghs * se.duration_min / 60.0)::numeric(10, 2)
       END                                             AS charged_ghs
FROM chain c
JOIN session se ON se.session_id = c.session_id
JOIN tutor t ON t.tutor_id = se.tutor_id
JOIN session_participant sp ON sp.session_id = se.session_id
JOIN student st ON st.student_id = sp.student_id AND st.full_name = 'Abena Osei'
JOIN student_rate_period rate
  ON rate.student_id = sp.student_id
 AND se.starts_at::date >= rate.valid_from
 AND (rate.valid_until IS NULL OR se.starts_at::date < rate.valid_until)
ORDER BY step;

-- Q4 (audit). Lists every recorded change to the sessions in that chain: who made it and when.
--     The seeded rows show the initial load; every later reschedule, cancellation or attendance
--     change made through the application appears here with the staff member's id.
SELECT cr.changed_at,
       cr.changed_by,
       cr.table_name,
       cr.action,
       cr.old_values ->> 'status'     AS status_before,
       cr.new_values ->> 'status'     AS status_after,
       cr.old_values ->> 'starts_at'  AS starts_before,
       cr.new_values ->> 'starts_at'  AS starts_after
FROM change_record cr
WHERE cr.table_name = 'session'
  AND (cr.row_key ->> 'session_id')::int IN (36, 37, 38)
ORDER BY cr.changed_at, cr.change_id;

-- Q5. Finds a student's hourly rate on a given date: the rate whose period contains the date.
--     Example from the brief. Expected: Kojo Mensah on 2025-02-10 = 60.00 (the export's 70 is
--     his rate from 15 Feb).
WITH asked AS (
    SELECT 'Kojo Mensah'::text AS student_name, DATE '2025-02-10' AS on_date
)
SELECT st.full_name AS student,
       a.on_date,
       rate.hourly_rate_ghs,
       rate.valid_from,
       rate.valid_until
FROM asked a
JOIN student st ON st.full_name = a.student_name
JOIN student_rate_period rate
  ON rate.student_id = st.student_id
 AND a.on_date >= rate.valid_from
 AND (rate.valid_until IS NULL OR a.on_date < rate.valid_until);
