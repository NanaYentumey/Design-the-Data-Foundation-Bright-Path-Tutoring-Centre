# Bright Path Tutoring Centre: Data Foundation

The data foundation for a one-to-one tutoring centre that is about to add group sessions:
- a PostgreSQL database that answers the centre's questions
- a rule that never lets a tutor be double-booked
- full history of reschedules and rates, plus who changed what and when
- a Java (JDBC) data-access layer on top

**Today is treated as 2025-02-28; "last month" is February 2025** (see `BUSINESS_QUESTIONS.md`).

## Contents

- [Where each deliverable is](#where-each-deliverable-is)
- [The rule: a tutor can never be booked for two students in the same slot](#the-rule-a-tutor-can-never-be-booked-for-two-students-in-the-same-slot)
- [Setting up](#setting-up)
- [Running the SQL](#running-the-sql)
- [Running the Java layer](#running-the-java-layer)
  - [Create, read, update and delete](#create-read-update-and-delete)
  - [Checking that the tests catch bugs](#checking-that-the-tests-catch-bugs)
  - [How the Java layer is built](#how-the-java-layer-is-built)
- [How the work was committed](#how-the-work-was-committed)

## Where each deliverable is

| Deliverable | File |
|---|---|
| Conceptual and logical ERD, ambiguity log | [`MODEL.md`](MODEL.md) §1–6 (committed alone, before any schema) |
| Design rationale (3NF, group sessions, progress notes) | [`MODEL.md`](MODEL.md) §7–14 |
| Schema (DDL) | [`db/01_schema.sql`](db/01_schema.sql), [`db/02_audit.sql`](db/02_audit.sql) |
| Seed data | [`db/03_seed.sql`](db/03_seed.sql): the CSV exports, cleaned, with self-checks |
| SQL answers to the business questions | [`sql/business_questions.sql`](sql/business_questions.sql) |
| Proof the rule holds | [`sql/rule_checks.sql`](sql/rule_checks.sql), [`sql/demo_double_booking.sql`](sql/demo_double_booking.sql) |
| Improvement beyond the brief | [`db/04_billing_statement.sql`](db/04_billing_statement.sql) (rationale in `MODEL.md` §13) |
| Java data-access layer for two entities, full CRUD | [`StudentRepository`](java/src/main/java/com/amalitech/brightpath/student/StudentRepository.java) and [`SessionRepository`](java/src/main/java/com/amalitech/brightpath/session/SessionRepository.java), with their JDBC classes ([method map](#create-read-update-and-delete)) |
| Runnable demo from plain Java | [`Demo.java`](java/src/main/java/com/amalitech/brightpath/Demo.java): `mvn -f java/pom.xml compile exec:java` |
| Tests | [`java/src/test/`](java/src/test/): 130 tests, plus [mutation testing](#checking-that-the-tests-catch-bugs); results of the last runs in [`docs/evidence/`](docs/evidence/) |

The original starter files (`data/`, `BUSINESS_QUESTIONS.md`) are unchanged.

## The rule: a tutor can never be booked for two students in the same slot

Two parts, both enforced by the database:
- **`tutor_not_double_booked`:** an exclusion constraint. A tutor's scheduled or completed
  sessions may not overlap in time.
- **`session_within_capacity`:** a trigger. A session never holds more students than its
  capacity, so a one-to-one session cannot take a second student.

The export's double booking (sessions 39 and 40, Mr Adjei, 2025-02-25 13:00) is why session 40 is
not in the seed. `sql/demo_double_booking.sql` tries to insert it and is refused.

## Setting up

You need PostgreSQL 17 or later and `psql`. Run every command from the repository root.

**Option A: PostgreSQL installed locally** (Windows paths shown).

1. As the `postgres` superuser, create a role and two databases: one for the data, one for the
   Java tests. Choose your own password in place of `change-me`.

   ```powershell
   $pgBin = "C:\Program Files\PostgreSQL\19\bin"
   & "$pgBin\psql.exe" -U postgres -c "CREATE ROLE brightpath LOGIN PASSWORD 'change-me'"
   & "$pgBin\createdb.exe" -U postgres -O brightpath brightpath
   & "$pgBin\createdb.exe" -U postgres -O brightpath brightpath_test
   ```

2. Build and seed the database:

   ```powershell
   & "$pgBin\psql.exe" -U brightpath -d brightpath -v ON_ERROR_STOP=1 -f db/01_schema.sql -f db/02_audit.sql -f db/03_seed.sql -f db/04_billing_statement.sql
   ```

**Option B: Docker**, as in the original lab notes:

```bash
docker run --name labdb -e POSTGRES_PASSWORD=lab -p 5432:5432 -d postgres:17
psql -h localhost -U postgres -c "CREATE DATABASE brightpath" -c "CREATE DATABASE brightpath_test"
psql -h localhost -U postgres -d brightpath -v ON_ERROR_STOP=1 -f db/01_schema.sql -f db/02_audit.sql -f db/03_seed.sql -f db/04_billing_statement.sql
```

The scripts can be rerun at any time: `01_schema.sql` drops and recreates the `brightpath`
schema, which resets everything to the seed.

## Running the SQL

```powershell
& "$pgBin\psql.exe" -U brightpath -d brightpath -f sql/business_questions.sql
& "$pgBin\psql.exe" -U brightpath -d brightpath -v ON_ERROR_STOP=1 -f sql/rule_checks.sql
& "$pgBin\psql.exe" -U brightpath -d brightpath -f sql/demo_double_booking.sql
```

- `business_questions.sql`: each query's comment states the result it should give.
- `rule_checks.sql`: prints 18 `PASS` lines (checks 1 to 15) and changes nothing (it rolls back).
- `demo_double_booking.sql`: is meant to end in an error. That error is the database refusing the
  double booking.

Expected answers:

| Question | Answer |
|---|---|
| 1. Sessions per tutor, February | Mr Adjei 13, Mr Tetteh 12, Ms Bonsu 7, Ms Owusu 0 |
| 2. Revenue by subject, February | English 700.00, Science 620.00, French 440.00, Maths 340.00 GHS |
| 3. Students slipping on attendance | Selorm Agbeko: 2 no-shows, 2 cancellations |
| 4. Abena Osei's 19 Feb Science session | Booked 12 Feb → moved to 13 Feb → moved to 19 Feb; charged 60 (rate rose from 50 on 15 Feb) |
| 5. Kojo Mensah's rate on 2025-02-10 | 60.00 |

## Running the Java layer

Needs JDK 21 or later and Maven 3.9 or later; the build checks both and says clearly if either is
too old. Every plugin version is pinned, so the build is the same on any machine. The layer reads
its connection from environment variables, so no credentials are stored in the code. In
PowerShell:

```powershell
$env:BRIGHTPATH_DB_URL = "jdbc:postgresql://localhost:5432/brightpath"
$env:BRIGHTPATH_DB_USER = "brightpath"
$env:BRIGHTPATH_DB_PASSWORD = "change-me"
mvn -f java/pom.xml compile exec:java
```

The demo shows create, read, update and delete for students and sessions, including a student
named O'Brien stored safely (the quote is a parameter, never part of the SQL). It also shows the
database refusing four things:
- deleting a student who has history (`ReferentialIntegrityException`)
- the export's double booking: Mr Adjei for Kojo at 13:00 on 25 Feb (`TutorDoubleBookedException`)
- a second student in a one-to-one session (`SessionFullException`)
- deleting session 39, which already took place (`InvalidSessionChangeException`)

It can be run again and again: its sessions end cancelled, rescheduled or removed, which frees the
tutor's time. Each run adds two sessions to the history (one rescheduled, one cancelled).

### Create, read, update and delete

Each change has its own named operation, so the rules for it live in one place:

| | Students (`StudentRepository`) | Sessions (`SessionRepository`) |
|---|---|---|
| **Create** | `create(NewStudent)` | `book(Booking)`: the session and its students together |
| **Read** | `findById`, `findAll` | `findById` |
| **Update** | `rename`, `moveToGuardian` (refused once booked), `deactivate` | `reschedule` (a new linked session), `markCompleted`, `cancel`, `recordAttendance` |
| **Delete** | `deleteAddedInError` (refused once the student has history) | `deleteBookingMadeInError` (only an untouched scheduled session) |

Deletes are deliberately narrow: history is never removed, so a student who leaves is
deactivated and a session that is called off is cancelled.

The tests rebuild a **separate** database before each test, chosen by their own variables so
they can never touch the real data:

```powershell
$env:BRIGHTPATH_TEST_DB_URL = "jdbc:postgresql://localhost:5432/brightpath_test"
$env:BRIGHTPATH_TEST_DB_USER = "brightpath"
$env:BRIGHTPATH_TEST_DB_PASSWORD = "change-me"
mvn -f java/pom.xml verify
```

That runs 130 tests, including the demo, whose complete output is checked line by line. The
tests find the `db/` scripts from where they were compiled, so the command works from any folder.
The coverage report is written to `java/target/site/jacoco/index.html`. The summary of the last
run is in [`docs/evidence/test-summary.txt`](docs/evidence/test-summary.txt).

### Checking that the tests catch bugs

Coverage only shows which code the tests ran, not whether they would notice it being wrong.
Mutation testing (PIT, as §9 "Test-Driven Development" of the *AmaliTech Coding Standards, Java
Edition* suggests) checks that: it plants small bugs in the code, one at a time, and reruns the
tests against each. It takes about 10 minutes, so it is not part of the normal build. With the
test-database variables set:

```powershell
mvn -f java/pom.xml test-compile org.pitest:pitest-maven:mutationCoverage
```

The report is written to `java/target/pit-reports/index.html`. `Demo` and the `demo` package
are left out: they only wire the layer together and print the walkthrough, and `DemoTest` already
checks that output line by line. The mutations are spent on the code that enforces the rules.

The last run planted 123 bugs and the tests caught 119 (97%; test strength 99%). The 4 left
cannot be caught by design: three guard lines that can never run (an INSERT that returns no row,
a session missing straight after it was saved), and one change to a value the code reads but
never uses. The full summary, with the command and date, is in
[`docs/evidence/pit-summary.txt`](docs/evidence/pit-summary.txt).

### How the Java layer is built

- **Depend on abstractions.** Callers use the `StudentRepository` and `SessionRepository`
  interfaces. The JDBC classes behind them take a `Transactions` interface, not a concrete
  class, and the error translator is passed into `TransactionRunner`. Only `Demo.main` wires the
  concrete classes together.
- **One class, one job.** `JdbcSessionRepository` holds the operations, `SessionStatements` holds
  the session SQL and row mapping, `Sql` runs statements, and `Session` holds the rules. The demo
  is split the same way: `StudentWalkthrough` and `SessionWalkthrough` are its two sections,
  `ConsoleReport` prints them, and `Demo` only wires them together.
- **SQL is safe from injection.** `Sql` runs only fixed statements with `?` placeholders and
  binds every value as a parameter. No SQL is ever built from input.
- **No leaks.** `Sql` closes every statement and result set with try-with-resources, also on the
  error path, and `TransactionRunner` closes the connection. The repositories never touch a
  `Connection` or `ResultSet`; callers get records (`Student`, `Session`).
- **One transaction per operation.** Booking a session and its students is all or nothing. Each
  transaction tells the database which staff member is acting, for the audit trail.
- **Exceptions say what went wrong and whether retrying helps.** Every business rule has a
  named exception under `RuleViolationException`: `TutorDoubleBookedException`,
  `SessionFullException`, `MissingRateException`, `GuardianChangeRefusedException`,
  `ReferentialIntegrityException` and `InvalidSessionChangeException`. Retrying those gives the
  same answer. A real database failure, such as a lost connection, is a separate
  `DataAccessException`, so code that retries on failures never retries a refusal.
  `RecordNotFoundException` means the id named nothing. All keep the original error as their
  cause. A new database rule is one more entry in `KnownErrorRules`; `SqlErrorTranslator` is
  given that list and never changes for a new rule.
- **Bad input is refused at the door.** Every public constructor and method refuses `null` at
  once with a `NullPointerException` naming the field. A value that is there but wrong, such as
  a blank name or a slot of zero minutes, gets an `IllegalArgumentException` with our own message.
- **Errors are logged once, at the top.** Nothing in the layer logs or prints an error: it
  throws, with the cause attached, and the caller decides. `Demo.main` is the one boundary. It
  catches a `MissingSettingException` or a `BrightPathException`, logs it once with
  `System.Logger` at `ERROR`, cause included, and exits with status 1. Anything else is a bug
  and is left to show its full stack trace. The demo's expected refusals are not errors, so
  `ConsoleReport` prints them as part of the walkthrough.
- **Session changes never rewrite history.** `Session` decides which changes are allowed, and
  `SessionStatus` says which attendance each state can take, so these rules are tested without a
  database. `reschedule` creates a new session linked to the old. Only a scheduled, untouched
  session that replaced nothing can be deleted, as a booking made in error.

## How the work was committed

The lab asks for the data model to be committed before the schema. Oldest first:

1. `9c751ff`: the starter brief, business questions and raw CSV exports, unchanged
2. `91d4372`: `MODEL.md` alone (conceptual and logical ERDs, ambiguity log)
3. `ed9d254`: the schema, built from that model

Run `git log --reverse --oneline` to see the full order.
