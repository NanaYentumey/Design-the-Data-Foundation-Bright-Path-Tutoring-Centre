# Bright Path Tutoring Centre: Data Model

This file holds the data model for the centre: what the current records get wrong, the conceptual
and logical ERDs, and the ambiguity log. It was committed on its own, before any schema was written.
The design rationale will be added below it later.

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

Entities and relationships only. Crow's foot notation: `||` exactly one, `o|` zero or one,
`|{` one or more, `o{` zero or more.

```mermaid
erDiagram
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
    STAFF ||--o{ CHANGE_RECORD : "makes"
    SESSION ||--o{ CHANGE_RECORD : "has history in"
```

In words:

- A **guardian** is billed for one or more **students**. Each student has exactly one billing guardian.
- A **student** has a history of **rates**. Each rate is recorded by a member of **staff** and starts
  on a date.
- A **tutor** teaches **sessions** in a **subject**, and lists the subjects they specialise in.
- A **session** has one or more **participants**. One-to-one sessions have one, and the coming group
  sessions will have several. Attendance is recorded per participant.
- A session can be **rescheduled as** at most one new session. The chain of reschedules is the
  session's history.
- Each participant in a session may have one **progress note**.
- Every change to a session or a booking is kept as a **change record**: who, when, before and after.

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
    STAFF ||--o{ CHANGE_RECORD : "makes"
    SESSION ||--o{ CHANGE_RECORD : "has history in"
```

Notes on the logical model:

- `CHANGE_RECORD.changed_by` is text, not a foreign key. A change made outside the application, for
  example by a DBA in psql, must still be recorded, and then the database user is the best "who"
  available.
- "One or more participants per session" and "one or more rates per student" are minimums the
  database cannot enforce with keys alone. The application creates a session and its participants
  together, and the seed checks that every billable session has a rate.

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
