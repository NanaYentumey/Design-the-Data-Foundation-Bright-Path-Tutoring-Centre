"""Generates db/03_seed.sql from the raw CSV exports. Usage, from the repo root: python -I db/generate_seed.py ."""
import csv
import sys
from pathlib import Path

repo = Path(sys.argv[1])
data = repo / "data"
LEFT_OUT = {"40"}  # double-booked with 39; see MODEL.md ambiguity log
STARTING_RATE_DATE = "2025-01-01"

sessions = list(csv.DictReader(open(data / "sessions.csv", encoding="utf-8")))
tutors = list(csv.DictReader(open(data / "tutors.csv", encoding="utf-8")))
rate_log = list(csv.DictReader(open(data / "rate_changes.csv", encoding="utf-8")))
kept = [s for s in sessions if s["session_id"] not in LEFT_OUT]


def q(value):
    return "'" + value.replace("'", "''") + "'"


def ordered_unique(values):
    return list(dict.fromkeys(values))


start_lookup = {s["scheduled_for"]: s["session_id"] for s in sessions
                if s["status"] == "RESCHEDULED"}
status_map = {
    "COMPLETED": ("COMPLETED", "ATTENDED"),
    "NO_SHOW": ("COMPLETED", "NO_SHOW"),
    "CANCELLED": ("CANCELLED", "CANCELLED"),
    "RESCHEDULED": ("RESCHEDULED", "BOOKED"),
}

out = []
w = out.append
w("-- Bright Path Tutoring Centre: seed data, cleaned from the CSV exports in data/.")
w("-- Run after 02_audit.sql. Decisions applied here are recorded in MODEL.md (ambiguity log):")
w("--   * session 40 is left out: it double-books Mr Adjei with session 39 at 2025-02-25 13:00;")
w("--   * each export status is split into a session status and a participant attendance;")
w("--   * students with no logged rate change start on their export rate from 2025-01-01;")
w("--   * the rate log's old rate is checked against the history, not stored.")
w("-- Session numbers are kept from the export so every row can be traced back to it.")
w("")
w("SET search_path = brightpath, public;")
w("")
w("BEGIN;")
w("")
w("INSERT INTO staff (full_name, role) VALUES ('Centre manager', 'Centre manager');")
w("")

guardians = ordered_unique((s["guardian_name"], s["guardian_phone"], s["guardian_email"].lower())
                           for s in sessions)
w("-- One row per family. The export spells one address two ways; lower case is kept.")
w("INSERT INTO guardian (full_name, phone, email) VALUES")
w(",\n".join(f"    ({q(n)}, {q(p)}, {q(e)})" for n, p, e in guardians) + ";")
w("")

students = ordered_unique((s["student_name"], s["guardian_email"].lower()) for s in sessions)
w("INSERT INTO student (full_name, guardian_id)")
w("SELECT v.full_name, g.guardian_id")
w("FROM (VALUES")
w(",\n".join(f"    ({q(n)}, {q(e)})" for n, e in students))
w(") AS v (full_name, guardian_email)")
w("JOIN guardian g ON lower(g.email) = v.guardian_email;")
w("")

w("INSERT INTO tutor (display_name) VALUES")
w(",\n".join(f"    ({q(t['tutor'])})" for t in tutors) + ";")
w("")
subjects = ordered_unique(sub.strip() for t in tutors for sub in t["subjects"].split(";"))
subjects += [s for s in ordered_unique(x["subject"] for x in sessions) if s not in subjects]
w("INSERT INTO subject (name) VALUES")
w(",\n".join(f"    ({q(s)})" for s in subjects) + ";")
w("")
w("-- tutors.csv \"subjects\" held a list in one cell; one row per tutor and subject here.")
w("INSERT INTO tutor_subject (tutor_id, subject_id)")
w("SELECT t.tutor_id, s.subject_id")
w("FROM (VALUES")
pairs = [(t["tutor"], sub.strip()) for t in tutors for sub in t["subjects"].split(";")]
w(",\n".join(f"    ({q(a)}, {q(b)})" for a, b in pairs))
w(") AS v (tutor, subject)")
w("JOIN tutor t ON t.display_name = v.tutor")
w("JOIN subject s ON s.name = v.subject;")
w("")

logged = {r["student_name"]: r for r in rate_log}
rate_rows = []
for name, _ in students:
    export_rate = next(s["hourly_rate_ghs"] for s in sessions if s["student_name"] == name)
    if name in logged:
        r = logged[name]
        rate_rows.append((name, STARTING_RATE_DATE, r["old_rate_ghs"], STARTING_RATE_DATE))
        rate_rows.append((name, r["effective_from"], r["new_rate_ghs"], r["effective_from"]))
    else:
        rate_rows.append((name, STARTING_RATE_DATE, export_rate, STARTING_RATE_DATE))
w("-- The export's rate column is each student's current rate. The history comes from the rate")
w("-- log; students with no logged change keep their export rate from the starting date. When")
w("-- the existing rows were recorded is unknown, so the effective date stands in for it.")
w("INSERT INTO student_rate (student_id, effective_from, hourly_rate_ghs, recorded_by, recorded_at)")
w("SELECT st.student_id, v.effective_from::date, v.rate, sf.staff_id, v.recorded_at::timestamptz")
w("FROM (VALUES")
w(",\n".join(f"    ({q(n)}, {q(d)}, {r}.00, {q(at)})" for n, d, r, at in rate_rows))
w(") AS v (student, effective_from, rate, recorded_at)")
w("JOIN student st ON st.full_name = v.student")
w("JOIN staff sf ON sf.full_name = 'Centre manager';")
w("")

w("INSERT INTO session (session_id, tutor_id, subject_id, starts_at, duration_min, status,")
w("                     rescheduled_from_id)")
w("SELECT v.session_id, t.tutor_id, s.subject_id, v.starts_at::timestamp, v.duration_min, v.status,")
w("       v.rescheduled_from_id")
w("FROM (VALUES")
rows = []
for s in kept:
    previous = start_lookup.get(s["rescheduled_from"], "NULL") if s["rescheduled_from"] else "NULL"
    status = status_map[s["status"]][0]
    rows.append(f"    ({s['session_id']}, {q(s['tutor'])}, {q(s['subject'])}, "
                f"{q(s['scheduled_for'])}, {s['duration_min']}, {q(status)}, {previous})")
w(",\n".join(rows).replace("NULL)", "NULL::int)", 1))
w(") AS v (session_id, tutor, subject, starts_at, duration_min, status, rescheduled_from_id)")
w("JOIN tutor t ON t.display_name = v.tutor")
w("JOIN subject s ON s.name = v.subject;")
w("")
w("SELECT setval(pg_get_serial_sequence('brightpath.session', 'session_id'),")
w("              (SELECT max(session_id) FROM session));")
w("")

w("INSERT INTO session_participant (session_id, student_id, attendance)")
w("SELECT v.session_id, st.student_id, v.attendance")
w("FROM (VALUES")
w(",\n".join(f"    ({s['session_id']}, {q(s['student_name'])}, {q(status_map[s['status']][1])})"
             for s in kept))
w(") AS v (session_id, student, attendance)")
w("JOIN student st ON st.full_name = v.student;")
w("")

noted = [s for s in kept if s["progress_notes"].strip()]
w("-- Notes are dated at the end of their session; the export has no writing time.")
w("INSERT INTO progress_note (session_id, student_id, body, written_at)")
w("SELECT v.session_id, st.student_id, v.body,")
w("       (se.starts_at + se.duration_min * interval '1 minute') AT TIME ZONE 'Africa/Accra'")
w("FROM (VALUES")
w(",\n".join(f"    ({s['session_id']}, {q(s['student_name'])}, {q(s['progress_notes'])})"
             for s in noted))
w(") AS v (session_id, student, body)")
w("JOIN student st ON st.full_name = v.student")
w("JOIN session se ON se.session_id = v.session_id;")
w("")

log_values = ",\n".join(
    f"            ({q(r['student_name'])}, {r['old_rate_ghs']}.00, {r['new_rate_ghs']}.00, "
    f"{q(r['effective_from'])})" for r in rate_log)
w(f"""-- Self-checks: the load fails loudly instead of leaving quietly wrong data.
DO $$
BEGIN
    IF (SELECT count(*) FROM session) <> {len(kept)}
       OR (SELECT count(*) FROM session_participant) <> {len(kept)}
       OR (SELECT count(*) FROM student) <> {len(students)}
       OR (SELECT count(*) FROM tutor) <> {len(tutors)}
       OR (SELECT count(*) FROM progress_note) <> {len(noted)} THEN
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
{log_values}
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

COMMIT;""")

(repo / "db" / "03_seed.sql").write_text("\n".join(out) + "\n", encoding="utf-8")
print(f"sessions={len(kept)} students={len(students)} guardians={len(guardians)} "
      f"rates={len(rate_rows)} notes={len(noted)} subjects={subjects}")
