# Bright Path Tutoring Centre: Data Model

This file holds the data model for the centre: what the current records get wrong, the conceptual
and logical ERDs, and the ambiguity log. It was first committed on its own, before any schema was
written. The design rationale follows it (§7 onwards), and later refinements are visible in the
commit history.

## Contents

**Data model** (committed before any schema)

1. [What the current records show](#1-what-the-current-records-show)
2. [Conceptual ERD](#2-conceptual-erd)
3. [Logical ERD](#3-logical-erd)
4. [The rule the database must enforce](#4-the-rule-the-database-must-enforce)
5. [How the model answers the business questions](#5-how-the-model-answers-the-business-questions)
6. [Ambiguity log](#6-ambiguity-log)

**[Design rationale](#design-rationale)**

7. [Key modelling decisions](#7-key-modelling-decisions)
8. [Normalisation, table by table](#8-normalisation-table-by-table)
9. [Referential actions](#9-referential-actions)
10. [Why an exclusion constraint](#10-why-an-exclusion-constraint)
11. [Taking on group sessions without a rebuild](#11-taking-on-group-sessions-without-a-rebuild)
12. [Where the progress notes belong](#12-where-the-progress-notes-belong)
13. [The improvement: a monthly statement for each family](#13-the-improvement-a-monthly-statement-for-each-family)
14. [Open questions for the manager](#14-open-questions-for-the-manager)

## 1. What the current records show

The three CSV exports are how the centre keeps its records today. Each problem below is evidence for
a modelling decision.

| Problem in the export | Example | What it breaks | Model response |
|---|---|---|---|
| Guardian name, phone and email repeat on every session row | Selorm Agbeko's guardian appears 9 times | 3NF: session → student → guardian is a transitive dependency. An edit in one row leaves the others stale | `guardian` table. `student` references it |
| One cell holds a list | `tutors.subjects` = "Maths; Science" | 1NF: values are not atomic | `tutor_subject` link table |
| The rate column shows the student's current rate, not the rate charged | Kojo shows 70 on 10 Feb, but his rate was 60 until 15 Feb | The rate depends on the student and the date, not on the session. Old rates vanish | `student_rate` history with `effective_from` |
| A reschedule points at a time, not a session | Row 37 `rescheduled_from` = "2025-02-12 18:00" | No key to follow. Ambiguous if two sessions share a time | `session.rescheduled_from_id` references `session` |
| The rate log stores both the old and the new rate | `old_rate_ghs`, `new_rate_ghs` | The old rate is derivable from the previous row, so storing it is redundant | Store each rate once. Check `old_rate` while loading |
| Same email in two spellings | `tetteh.g@` and `TETTEH.G@` | Would create a duplicate guardian | Guardian email unique ignoring case |
| One tutor in two places at once | Sessions 39 and 40: Mr Adjei, 2025-02-25 13:00, two students | The business rule the centre needs most | An overlap-exclusion rule on the tutor's time (see §4) |
| Tutors teach subjects not on their list | 18 of 41 sessions, e.g. Mr Adjei teaching English | Either the list is out of date or tutors cover other subjects | Store specialisms, don't enforce (ambiguity log) |
| Progress notes are free text, often copy-pasted | 21 notes but only 4 distinct texts; "Fractions now solid" on an English session | Unstructured data of mixed quality | Separate `progress_note` table (rationale to follow) |
| A status column mixes session facts with student facts | NO_SHOW is about the student; RESCHEDULED is about the session | Breaks as soon as a session has several students | Split session status from participant attendance |

## 2. Conceptual ERD

The business's things and how they relate, as the centre would describe them: no attributes, no
link tables. Crow's foot notation: `||` exactly one, `o|` zero or one, `|{` one or more,
`o{` zero or more. The many-to-many relationships here become link tables in the logical ERD.

```mermaid
erDiagram
    GUARDIAN ||--|{ STUDENT : "is billed for"
    STUDENT ||--|{ RATE : "is charged at"
    STAFF ||--o{ RATE : "records"
    TUTOR }o--o{ SUBJECT : "specialises in"
    TUTOR ||--o{ SESSION : "teaches"
    SUBJECT ||--o{ SESSION : "is the topic of"
    STUDENT }|--o{ SESSION : "takes part in"
    SESSION |o--o| SESSION : "is rescheduled as"
    STUDENT ||--o{ PROGRESS_NOTE : "is described in"
    SESSION ||--o{ PROGRESS_NOTE : "is followed by"
```

In words:

- A **guardian** is billed for one or more **students**. Each student has exactly one billing guardian.
- A **student** has a history of **rates**. Each rate is recorded by a member of **staff** and starts
  on a date.
- A **tutor** specialises in any number of **subjects**, and a subject can have any number of
  specialist tutors (many-to-many).
- A **tutor** teaches **sessions**, each in one **subject**.
- A **session** has one or more **students**, and a student takes part in any number of sessions
  (many-to-many). One-to-one sessions have one student; the coming group sessions will have
  several. Whether each student attended belongs to that pairing, not to the session or the student.
- A session can be **rescheduled as** at most one new session. The chain of reschedules is the
  session's history.
- A **progress note** is written about one student after one session.
- Who changed a session, a booking or a student, and when, is kept in an audit trail. It is a log
  of changes to the things above, not a thing the business deals with, so it is not drawn here.

## 3. Logical ERD

Attributes, keys and cardinalities. PK = primary key, FK = foreign key, UK = unique.

```mermaid
erDiagram
    STAFF {
        int staff_id PK
        text full_name
        text role
    }
    GUARDIAN {
        int guardian_id PK
        text full_name
        text phone
        text email UK "unique ignoring case"
    }
    STUDENT {
        int student_id PK
        text full_name
        int guardian_id FK
        boolean active
    }
    STUDENT_RATE {
        int student_id PK, FK
        date effective_from PK
        numeric hourly_rate_ghs "greater than 0"
        int recorded_by FK "staff"
        timestamptz recorded_at
    }
    TUTOR {
        int tutor_id PK
        text display_name UK
        boolean active
    }
    SUBJECT {
        int subject_id PK
        text name UK
    }
    TUTOR_SUBJECT {
        int tutor_id PK, FK
        int subject_id PK, FK
    }
    SESSION {
        int session_id PK
        int tutor_id FK
        int subject_id FK
        timestamp starts_at "Accra local time"
        int duration_min "greater than 0"
        int capacity "1 for one-to-one"
        text status "SCHEDULED, COMPLETED, CANCELLED, RESCHEDULED"
        int rescheduled_from_id FK, UK "the session this one replaces"
    }
    SESSION_PARTICIPANT {
        int session_id PK, FK
        int student_id PK, FK
        text attendance "BOOKED, ATTENDED, NO_SHOW, CANCELLED"
    }
    PROGRESS_NOTE {
        int note_id PK
        int session_id FK "with student_id, one note per participant"
        int student_id FK
        text body
        timestamptz written_at
    }
    CHANGE_RECORD {
        bigint change_id PK
        text table_name
        text action "INSERT, UPDATE, DELETE"
        jsonb row_key
        jsonb old_values
        jsonb new_values
        text changed_by "staff id, or the database user"
        timestamptz changed_at
    }

    GUARDIAN ||--|{ STUDENT : "is billed for"
    STUDENT ||--|{ STUDENT_RATE : "is charged at"
    STAFF ||--o{ STUDENT_RATE : "records"
    TUTOR ||--o{ TUTOR_SUBJECT : "specialises in"
    SUBJECT ||--o{ TUTOR_SUBJECT : "is taught by"
    TUTOR ||--o{ SESSION : "teaches"
    SUBJECT ||--o{ SESSION : "is the topic of"
    SESSION ||--|{ SESSION_PARTICIPANT : "is booked for"
    STUDENT ||--o{ SESSION_PARTICIPANT : "takes part in"
    SESSION |o--o| SESSION : "is rescheduled as"
    SESSION_PARTICIPANT ||--o| PROGRESS_NOTE : "is described by"
```

Notes on the logical model:

- The two many-to-many relationships of the conceptual model are resolved into link tables:
  `TUTOR_SUBJECT`, and `SESSION_PARTICIPANT`, which also carries each student's attendance.
- `CHANGE_RECORD` has no relationship lines on purpose. `changed_by` is text, not a foreign key:
  a change made outside the application, for example by a DBA in psql, must still be recorded,
  and then the database user is the best "who" available. `row_key` names the changed row of any
  audited table, so it cannot be a foreign key to one table either.
- "One or more participants per session" and "one or more rates per student" are minimums keys
  alone cannot enforce. The application creates a session and its participants together, and a
  trigger refuses to book any student who has no rate in force on the session date.

## 4. The rule the database must enforce

**A tutor can never be booked for two students in the same slot.**

- A "slot" is any overlap in time for the same tutor, not just an identical start time. A booking
  from 13:30 to 14:30 clashes with one from 13:00 to 14:00.
- Only sessions that occupy the tutor count: SCHEDULED and COMPLETED, no-shows included. A
  CANCELLED or RESCHEDULED session frees its slot so it can be rebooked.
- The database refuses the clashing row itself. An application check is not enough, because two
  bookings can arrive at the same moment.
- A group session is one session with several participants, so it occupies one slot. The rule still
  holds for group sessions.

## 5. How the model answers the business questions

| Question | Tables | Approach |
|---|---|---|
| 1. Sessions per tutor last month | tutor, session, session_participant | Start from every tutor, so Ms Owusu shows 0. Count COMPLETED sessions with an attended participant in February |
| 2. Revenue by subject | session, session_participant, student_rate, subject | Each attended participant × the rate in force on the session date × hours |
| 3. Students slipping on attendance | session_participant, session, student | Count NO_SHOW and CANCELLED attendance in February, keep 2 or more |
| 4. A session's full history | session (following `rescheduled_from_id`), student_rate | Walk the reschedule chain back from the 19 Feb session. Show the rate at booking and on the day |
| 5. A student's rate on a date | student_rate | The latest rate with `effective_from` on or before that date |

## 6. Ambiguity log

| What the brief leaves unclear | Decision | Why |
|---|---|---|
| Can one guardian have several students? | Yes: guardian 1 to many students | Families are billed, and siblings are common. Repeating the guardian per student breaks 3NF |
| Can a student have two guardians? | Not for now: one billing guardian per student | The data has exactly one per student. A link table can be added later without changing other tables |
| What is a "slot"? | Any time overlap for the same tutor | Durations can vary. Checking only identical start times would miss partial overlaps |
| Which sessions block a tutor's time? | SCHEDULED and COMPLETED (including no-shows). CANCELLED and RESCHEDULED do not | A cancelled slot can be rebooked. A no-show still used the tutor's hour |
| Sessions 39 and 40 double-book Mr Adjei (2025-02-25 13:00) | Keep 39, leave 40 out of the seed, and record it here | The new rule can hold only one. 39 was entered first, so 40 is the booking the rule should have refused. It becomes the live demonstration of the rule. Q1 and Q2 reflect this (Adjei 13, Maths 340 GHS) |
| How do reschedules relate? | A reschedule creates a new session that points at the one it replaces. The old one becomes RESCHEDULED. Each session can be replaced at most once | Keeps every step for disputes. Matches how the export records it. The uniqueness stops one session turning into two |
| Is status about the session or the student? | Both, stored separately. Session status (SCHEDULED, COMPLETED, CANCELLED, RESCHEDULED) is the tutor's side. Attendance (BOOKED, ATTENDED, NO_SHOW, CANCELLED) is each student's side | With group sessions, one student can miss a session that still runs for the others |
| How do the export's statuses map? | COMPLETED → session COMPLETED, attendance ATTENDED. NO_SHOW → COMPLETED, NO_SHOW. CANCELLED → CANCELLED, CANCELLED. RESCHEDULED → RESCHEDULED, BOOKED | Each fact is stored once, where it belongs |
| What counts as a "delivered" session (Q1)? | A COMPLETED session with at least one ATTENDED participant | A no-show is not a delivered lesson. This matches the export's COMPLETED count |
| Who cancelled: the student or the centre? | The export doesn't say, so treat these as student cancellations. In future, a centre cancellation leaves attendance as BOOKED | Q3 is about students slipping. A centre cancellation should not count against a student |
| Are no-shows billed? | No. Revenue counts attended participants of completed sessions only | Q2 says "completed sessions". To confirm with the manager, since some centres charge no-shows |
| Is the rate per student, per subject or per type of session? | Per student, with history | Matches the data. Group pricing is an open question for the manager and can be added as a new dimension |
| Store the rate on each session, or work it out? | Work it out from the rate history and the session date | Storing it would duplicate a fact the history already holds. Rate history is never edited (corrections are new rows), so the answer cannot drift |
| Students with no rate change on record | Give them a starting rate from 2025-01-01, at the rate shown in the export | Without it they would have no rate and drop silently out of revenue. The seed checks every billable session has a rate |
| The rate log's `old_rate_ghs` | Not stored. Checked against the previous rate while loading | Derivable, so storing it would be redundant |
| When was each rate change recorded? | Unknown for the existing log. Use the effective date as the recorded time for those rows. New rows get the real time automatically | The export only has the effective date |
| "Who changed it and when" | Rates carry who recorded them and when. Every change to a session or booking writes a change record with who, when and the before and after values | The manager asked for it, and disputes need it |
| Who is "Centre manager"? | A member of staff, in a `staff` table | Gives "who" a real identity instead of free text |
| Tutors teaching subjects not on their list (18 of 41 sessions) | Store the list as specialisms. Don't block sessions outside it | Blocking would reject almost half the real history. To ask the manager whether the list is out of date |
| Guardian "Mr Tetteh" (Fiifi's guardian) and tutor Mr Tetteh | Different people | The guardian has their own phone and email, and nothing links them to the tutor |
| Guardian and tutor names have only a title and surname | Store the name as given in one field | No first names exist in the data. Splitting would invent data |
| Time zone | Local Accra time, no time zone stored | One centre in one place. Ghana is UTC+0 with no daylight saving |
| Email in two spellings | Store as given, unique ignoring case | Stops one guardian becoming two |
| Progress notes | One note per student per session, kept apart from the session itself | Notes describe one student in one session. In a group session each student gets their own. Where they are stored is argued in the rationale |
| Deleting records | History is never deleted. Students and tutors are deactivated instead. Only a booking made in error, before it happens, can be removed, and the removal is recorded | Disputes and audit depend on history surviving |
| Group sessions are coming | A participant table from day one. A one-to-one session is a session with capacity 1 | The change arrives without rebuilding the session table |
| Can a student be booked into two sessions at the same time? | Not enforced | The brief's rule is about tutors. The data has no such clash. A student-side overlap rule could be added later the same way, but it would need the session time on each booking |
| Can a student's billing guardian change? | Freely until the student has bookings, then not at all | Statements join each student to their guardian, so moving a booked student would move past lessons onto another family's bill. A real change of payer would need guardian history, which the brief does not ask for |
| Can a student be booked before they have a rate? | No | A lesson with no rate in force would drop silently out of revenue and the family's statement |
| When can attendance be recorded? | Before a session: booked or cancelled only. After it: attended, no-show or cancelled. Never on a cancelled or rescheduled session | Attendance must describe something that could have happened. Corrections after a session are allowed and audited |
| Can a session that replaced another be removed as a booking in error? | No; cancel it instead | Removing it would leave the old session marked RESCHEDULED with nothing after it, breaking the history |

---

# Design rationale

Written after the schema was built, to explain the choices behind it. The files referred to are
in `db/`, `sql/` and `java/`.

## 7. Key modelling decisions

1. **The rule lives in the database, in two parts.** An exclusion constraint
   (`tutor_not_double_booked`) refuses any two time-occupying sessions of one tutor whose times
   overlap. A capacity trigger (`session_within_capacity`) refuses more students than a session
   has places. The second part is needed because of the participant table: without it, adding a
   second student to a one-to-one session would book the tutor for two students in one slot, and
   the overlap rule would never see it.
2. **History is a chain of rows, never an edit.** A reschedule inserts a new session pointing at
   the one it replaces. A rate change inserts a new rate row. `student_rate` and `change_record`
   refuse UPDATE and DELETE, so a past bill can always be rebuilt exactly.
3. **The rate charged is derived, not stored.** `student_rate_period` turns the rate history into
   non-overlapping date ranges. Every query joins a session date to exactly one range. That gives
   the right historical rate (Kojo's 60 on 10 Feb, not the export's 70) and stops joins
   multiplying rows before a SUM.
4. **Session facts and student facts are stored apart.** Session status is the tutor's side.
   Attendance is each student's side. This is what lets one table hold both one-to-one and group
   sessions.
5. **Who and when** comes from the application. It names the acting staff member at the start of
   each transaction (`set_config('brightpath.staff_id', ?, true)`), and triggers write a
   `change_record` with the before and after values for sessions, bookings and students. A change
   made outside the application is still recorded, under the database user.
6. **Rules that protect the bills live in the database too.** A booking needs a rate in force on
   its date (`booking_has_rate`), a booked student's guardian cannot change
   (`student_guardian_fixed_once_booked`), and a reschedule can only point back to an older
   session (`reschedule_points_back`), so a chain can never loop. Every database function pins its
   `search_path`, so no caller can point it at a look-alike table to get round a rule.
7. **The rules for changing a session live on `Session` in Java,** next to its data: only a
   scheduled session can be moved, completed, cancelled or removed, and attendance must describe
   something that could have happened. The repository locks the session row first, so the check
   and the change cannot be separated by another transaction.

## 8. Normalisation, table by table

Each table is in third normal form: every non-key column depends on the key, the whole key, and
nothing but the key.

| Table | Key | Why no partial or transitive dependency remains |
|---|---|---|
| `staff` | `staff_id` | Single-column key, so no partial dependency. Name and role describe only the staff member |
| `guardian` | `guardian_id` (also unique: `lower(email)`) | Name, phone and email describe the guardian only. Email is a candidate key, and 3NF allows dependencies on candidate keys. In the export these columns depended on the student (a transitive dependency); here they are stored once |
| `student` | `student_id` | Name, guardian and active describe the student. Guardian details are reached through `guardian_id`, not copied |
| `tutor`, `subject` | `tutor_id`, `subject_id` | One descriptive column each, plus a unique name |
| `tutor_subject` | (`tutor_id`, `subject_id`) | All-key table with no other columns. It replaces the "Maths; Science" list that broke 1NF |
| `student_rate` | (`student_id`, `effective_from`) | The rate depends on the student *and* the date together: neither alone determines it, so there is no partial dependency. Who and when describe that one rate entry. The export's `old_rate` is left out because it is derivable from the previous row |
| `session` | `session_id` (also unique: `rescheduled_from_id`) | Tutor, subject, start, length, capacity and status describe the session. The end time is not stored (it is start plus length). The rate is not stored (it depends on the student and the date, not on the session) |
| `session_participant` | (`session_id`, `student_id`) | Attendance needs both halves of the key: one student's attendance at one session |
| `progress_note` | `note_id` (also unique: `session_id`, `student_id`) | Body and time describe the one note |
| `change_record` | `change_id` | A deliberate exception: `old_values` and `new_values` are JSON snapshots of a row as it was. An audit entry must record history as it happened. Normalising it would let later edits rewrite the past |

## 9. Referential actions

| Foreign key | Action | Business reason |
|---|---|---|
| `student → guardian` | RESTRICT | A family with students cannot vanish; their bills point at it |
| `student_rate → student`, `session_participant → student` | RESTRICT | A student with history keeps it. Leaving is `active = false` |
| `session → tutor`, `session → subject` | RESTRICT | Sessions that happened stay explainable |
| `session → session` (rescheduled from) | RESTRICT | Nothing in a reschedule chain can be deleted |
| `student_rate → staff` | RESTRICT | "Who recorded this rate" must stay answerable |
| `tutor_subject → tutor` | CASCADE | A specialism means nothing without its tutor |
| `tutor_subject → subject` | RESTRICT | A subject still listed as a specialism stays |
| `session_participant → session` | CASCADE | Only a booking made in error is ever deleted (the Java layer allows nothing else), and its bookings go with it. The audit trigger records the deletion |
| `progress_note → session_participant` | RESTRICT | A booking with a note is history, not a mistake, so its deletion is refused |

## 10. Why an exclusion constraint

- `UNIQUE (tutor_id, starts_at)` only catches identical start times. It would accept 13:00–14:00
  next to 13:30–14:30.
- A check in the application can be skipped by another program, a script or a DBA. It also fails
  under concurrency: two bookings checked at the same moment both see a free slot.
- The exclusion constraint compares time ranges with the overlap operator `&&` for the same tutor.
  It is enforced by an index that also catches a clashing row from another transaction that has
  not committed yet: the second booking waits, then fails.
- It applies only to SCHEDULED and COMPLETED sessions, so cancelling or rescheduling frees the
  slot (`sql/rule_checks.sql` check 7).
- The capacity trigger locks the session row before counting, so two concurrent bookings for the
  last place queue up instead of both succeeding. This relies on PostgreSQL's default READ
  COMMITTED isolation, which the application uses: the second booking's count then sees the
  first one's committed row.
- Proof: `sql/rule_checks.sql` (18 checks) and `sql/demo_double_booking.sql`.

## 11. Taking on group sessions without a rebuild

The coming change is already in the model:

- **One table for both.** A one-to-one session is a session with `capacity = 1` and one row in
  `session_participant`. A group session has a higher capacity and more rows.
- **The rule still holds.** It is about a tutor's time, and a group session is one block of that
  time. Capacity stops a one-to-one session quietly becoming a group.
- **Queries already count per participant.** Revenue (Q2), attendance (Q3) and the family
  statement need no change.
- **Notes and attendance are per student,** so each student in a group gets their own.
- **The Java layer already books groups.** A `Booking` carries a capacity and a list of students,
  so `new Booking(slot, 3, students)` books a group with the same `book` call as a one-to-one
  session. The demo books and removes a group of two, a Java test books a group up to its
  capacity, and `sql/rule_checks.sql` check 6 shows the database refusing one student more.
- **What remains is a business question, not a schema change:** whether group sessions are
  priced differently. If so, a rate dimension (for example rate per session type) is added to
  `student_rate`. Existing rows keep their meaning.

## 12. Where the progress notes belong

**Recommendation: keep them in PostgreSQL, in their own `progress_note` table.**

- **For a document store:** notes vary in shape and length, and a document store holds
  free-form, growing content without a schema. It would also suit notes that later carry
  attachments or rich formatting.
- **Against, for this business:**
  - Every use of a note is relational. A note is read alongside its session, student, tutor and
    attendance ("how is Selorm doing in English?"). In a separate store each of those becomes a
    join across two systems, by hand.
  - Consistency matters. A note must belong to a real booking. Here a foreign key guarantees that.
    In a second store, an orphaned or misfiled note goes unnoticed.
  - The volume is tiny: 20 notes a month. PostgreSQL `text` holds any length, full-text search
    covers "find notes mentioning fractions", and `jsonb` is there if notes ever gain structure.
  - A second database means a second system to run, back up, secure and keep in step, for no
    benefit at this size.
- **The data argues for more structure, not less.** 21 notes in the export hold only 4 distinct
  texts, some on the wrong subject ("Fractions now solid" on an English session). That looks like
  copy-pasting. Tying each note to one student in one session, with its own time, makes that
  visible. A later step could add structured fields (topic, rating) next to the free text.
- **When I would change my mind:** if notes became large media (recordings, scans), or were
  written by a separate system at high volume, a document store referenced by note id would make
  sense.

## 13. The improvement: a monthly statement for each family

`db/04_billing_statement.sql` adds `guardian_monthly_statement`:
- one line per lesson per family per month
- what happened
- the rate in force that day
- the amount
- the month's total

Why it adds value:
- The brief says sessions are "billed to the family", yet no question produces a bill.
- The disputes the manager describes come from bills nobody can explain. A statement built from
  the rate history explains every line before anyone asks. Abena's February statement shows 50
  before 15 Feb and 60 after, which settles the Q4 dispute on sight.
- Missed and cancelled lessons appear at 0.00, so families see they were not charged.
- It reconciles with Q2: February's statements total 2,100.00 GHS, the same as revenue by
  subject.

An index was considered instead and rejected:
- The data is 40 sessions, so no benefit could be measured.
- The exclusion constraint's index already serves "a tutor's sessions in a period".

## 14. Open questions for the manager

These are decided in the ambiguity log, but the business should confirm them:

1. Should no-shows be charged? (Currently no.)
2. Are group sessions priced differently?
3. Is the tutor subject list out of date, or should tutors be limited to it?
4. Who cancelled the two cancelled sessions: the student or the centre?
5. Which of sessions 39 and 40 really took place? (Currently 39.)
