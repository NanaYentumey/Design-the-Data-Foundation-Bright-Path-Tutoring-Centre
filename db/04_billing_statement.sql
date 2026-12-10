-- Improvement beyond the brief: a monthly statement for each family.
-- Run after 03_seed.sql.
--
-- Why: the centre bills families, yet none of the business questions produces a bill, and the
-- disputes the manager describes come from bills nobody can explain. This view gives every
-- guardian one line per booked lesson in a month: what happened, the rate in force that day and
-- what it cost, with the month's total on every line. A bill built this way explains itself, so
-- most disputes are answered before they start, and staff no longer total bills by hand.
--
-- Lessons that were missed or cancelled are listed at 0.00 so the family can see they were not
-- charged. Rescheduled bookings are left out: the lesson appears once, on the date it happened.

SET search_path = brightpath, public;

CREATE VIEW guardian_monthly_statement AS
WITH statement_line AS (
    SELECT g.guardian_id,
           g.full_name                                   AS guardian,
           g.email                                       AS guardian_email,
           date_trunc('month', se.starts_at)::date       AS statement_month,
           se.session_id,
           se.starts_at,
           st.full_name                                  AS student,
           su.name                                       AS subject,
           t.display_name                                AS tutor,
           se.duration_min,
           CASE
               WHEN se.status = 'COMPLETED' AND sp.attendance = 'ATTENDED' THEN 'Attended'
               WHEN se.status = 'COMPLETED' AND sp.attendance = 'NO_SHOW' THEN 'Missed (not charged)'
               WHEN se.status = 'CANCELLED' OR sp.attendance = 'CANCELLED' THEN 'Cancelled (not charged)'
               ELSE 'Booked'
           END                                           AS outcome,
           rate.hourly_rate_ghs                          AS rate_ghs,
           CASE
               WHEN se.status = 'COMPLETED' AND sp.attendance = 'ATTENDED'
                   THEN (rate.hourly_rate_ghs * se.duration_min / 60.0)::numeric(10, 2)
               ELSE 0.00
           END                                           AS amount_ghs
    FROM session se
    JOIN session_participant sp ON sp.session_id = se.session_id
    JOIN student st ON st.student_id = sp.student_id
    JOIN guardian g ON g.guardian_id = st.guardian_id
    JOIN subject su ON su.subject_id = se.subject_id
    JOIN tutor t ON t.tutor_id = se.tutor_id
    JOIN student_rate_period rate
      ON rate.student_id = sp.student_id
     AND se.starts_at::date >= rate.valid_from
     AND (rate.valid_until IS NULL OR se.starts_at::date < rate.valid_until)
    WHERE se.status <> 'RESCHEDULED'
)
SELECT statement_line.*,
       sum(amount_ghs) OVER (PARTITION BY guardian_id, statement_month) AS month_total_ghs
FROM statement_line;

-- Example: Mrs Osei's statement for February 2025.
--   SELECT starts_at, student, subject, tutor, outcome, rate_ghs, amount_ghs, month_total_ghs
--   FROM brightpath.guardian_monthly_statement
--   WHERE guardian = 'Mrs Osei' AND statement_month = DATE '2025-02-01'
--   ORDER BY starts_at;
