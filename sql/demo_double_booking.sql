-- Live review: try to store the double booking from the export (session 40) and watch the
-- database refuse it. This script is EXPECTED TO END IN AN ERROR:
--   ERROR:  conflicting key value violates exclusion constraint "tutor_not_double_booked"
--
-- Session 39 already books Mr Adjei for Adwoa Frimpong, Maths, 2025-02-25 13:00-14:00.
-- Session 40 in the export booked him for Kojo Mensah at the same time.

SET search_path = brightpath, public;

INSERT INTO session (tutor_id, subject_id, starts_at, duration_min, status)
SELECT t.tutor_id, s.subject_id, TIMESTAMP '2025-02-25 13:00', 60, 'SCHEDULED'
FROM tutor t, subject s
WHERE t.display_name = 'Mr Adjei'
  AND s.name = 'Maths';
