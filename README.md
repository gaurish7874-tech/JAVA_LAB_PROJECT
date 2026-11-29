# CodeRev — Smart LeetCode Revision System

CodeRev helps students keep what they solved. You record
each solved LeetCode-style problem with its topic, difficulty, confidence and approach
notes, and CodeRev builds a personalized, explainable revision schedule from difficulty,
confidence, revision recency, revision frequency and topic-wise weakness.

Built with a Java backend and a React frontend for the Java lab project (team GSK, group 3C33).

## Features

- **Problem management** — add, search, filter and delete solved problems
  (title, platform, topic, difficulty, confidence, approach notes, URL).
- **Deterministic revision scheduling** — the next revision date is computed as
  `baseInterval(confidence) x difficultyMultiplier x growth(pastRevisions)`,
  clamped to 1–60 days. Same state, same schedule: transparent and reproducible.
- **Daily recommendation** — every due problem gets a priority score
  `wc x confidenceNeed + wd x difficulty + wr x recencyDays + wf x revisionCount`
  (weights in `config/coderev.properties`), and the app shows the top pick with a
  full breakdown of *why* it was chosen.
- **Revision history** — every revision stores the confidence change, a performance
  percentage and its sequence number, written with the schedule update in one
  database transaction.
- **Analytics** — totals, due counts, per-difficulty and per-confidence distributions,
  per-topic averages and the weakest topic.
- **Data tools** — CSV export/import and full binary backup/restore via Java
  serialization; activity log written with `java.util.logging`.

## Web app (Java REST backend + React frontend)

The services, DAO layer and SQLite database sit behind a REST API (`coderev.web`), and `frontend/` is a React (Vite) app that talks to it. (The earlier JavaFX and console interfaces were removed; they remain in git history before this commit.)

**Why this backend:** the JDK's built-in `com.sun.net.httpserver` serves the API, so no
web framework or extra dependency is needed and the layers stay easy to explain
(`WebServer` = controller, `ProblemService` / `RevisionService` / `AnalyticsService` = service,
DAOs = persistence). `Json.java` is a small hand-written JSON reader/writer.

### Run (production style, one server on http://localhost:8080)

```bash
cd frontend && npm install && npm run build && cd ..   # once
./run-web.sh            # or: mvn compile exec:java
```

Open http://localhost:8080. The Java server also serves the built React app.

### Run (development, hot reload)

```bash
./run-web.sh                      # terminal 1: API on :8080
cd frontend && npm install && npm run dev   # terminal 2: http://localhost:5173 (proxies /api)
```

### Demo data and CSV import

An empty database shows empty pages, so for a presentation load the demo data once:

```bash
mvn compile exec:java -Dexec.args="--seed"     # or: ./run-web.sh --seed
```

`--seed` adds 11 LeetCode-style problems (several topics and difficulties, nine revisions with history, a few due today)
through the normal services, then starts the server. It does nothing if the database already has problems, so it is safe to repeat.

To use your own questions, open **Problems -> Import CSV**, pick a file and import. A ready-made file is in
`docs/sample-problems.csv`, and the dialog has a "Download sample template" link (`GET /api/import/template`).

| Column | Required | Notes |
| --- | --- | --- |
| `title` | yes | problem name |
| `topic` | yes | e.g. Arrays, Graphs, Dynamic Programming |
| `difficulty` | yes | EASY, MEDIUM or HARD |
| `confidence` | yes | 1 to 5 |
| `date_solved` | no | `yyyy-mm-dd`, not in the future; today if empty |
| `platform` | no | defaults to LeetCode |
| `link` | no | problem URL |
| `notes` | no | approach notes; wrap in quotes if it contains commas |

The header row is required, column order is free. Each row goes through the same validation, duplicate check and
revision scheduling as a problem added by hand, so due dates, priority scores and analytics all follow from the file.
Bad rows are rejected with the row number and reason (the header is row 1); the good rows are still imported.
`run-web.sh` needs `lib/sqlite-jdbc-*.jar` and `lib/slf4j-api-*.jar` when you do not use Maven.
Use `--port 9000` if 8080 is taken (then set `CODEREV_API=http://localhost:9000` for `npm run dev`).

### REST API

| Method and path | Purpose |
| --- | --- |
| `GET /api/dashboard` | counts, due problems with score and breakdown, top recommendation |
| `GET /api/problems?q=&topic=&difficulty=&confidence=` | list / filter problems |
| `POST /api/problems` | add a problem (`title, platform, topic, difficulty, confidence, dateSolved, approachNotes, url`) |
| `GET /api/problems/{id}` / `DELETE /api/problems/{id}` | read / delete (revisions cascade) |
| `GET /api/problems/{id}/revisions` | revision history |
| `POST /api/problems/{id}/revisions` | record a revision (`confidence`, `performance`) |
| `GET /api/analytics` | per-topic, per-difficulty, per-confidence statistics |
| `GET /api/topics` | distinct topics |
| `GET /api/export/csv` | CSV download |
| `POST /api/import/csv` | import problems from a CSV body (`text/csv`); returns `{total, imported, rejected, importedTitles, errors:[{row,title,message}]}` |
| `GET /api/import/template` | sample CSV template |
| `POST /api/backup` | serialized backup written to `backups/` |

Validation errors return 400, unknown ids 404, duplicates 409, each as `{"error": "..."}`.

## Architecture

Layered design with the DAO / Service / Web separation:

```
coderev
├── model       Problem, RevisionRecord, Difficulty, ConfidenceLevel (Serializable POJOs)
├── exception   CodeRevException, ValidationException, DuplicateProblemException,
│               ProblemNotFoundException, PersistenceException
├── dao         Database (SQLite + transactions), GenericDao<T,ID>,
│               ProblemDao / JdbcProblemDao, RevisionDao / JdbcRevisionDao
├── service     RevisionScheduler / SpacedRepetitionScheduler, PriorityScorer,
│               ProblemService, RevisionService, AnalyticsService
├── io          AppConfig (properties), CsvIO (character streams), BackupService (serialization)
├── util        AppLogger (java.util.logging), Validators
└── web         WebServer (REST API), Json (small JSON reader/writer)
frontend/       React (Vite) app: Dashboard, Problems, Analytics

```

## Tech stack

- Java 11+, SQLite via JDBC (`sqlite-jdbc`), React 18 + Vite
- Maven (`pom.xml`) or plain `javac` (`run-web.sh`)

## Build and run

See the run steps above. With Maven: `mvn compile exec:java` starts the API on port 8080 (add `-Dexec.args="--port 9000"` to change it).

Configuration lives in `config/coderev.properties` (database path, log file, and the
four recommendation weights). Runtime data goes to `data/`, logs to `logs/`,
exports to `exports/` and backups to `backups/` (all git-ignored).

## Syllabus mapping

| Unit | Where it shows up |
| --- | --- |
| 1 — OOP, packages, build tools | layered packages, enums with behaviour, `pom.xml` + build scripts |
| 2 — Exceptions, collections, generics | custom exception hierarchy, `GenericDao<T,ID>`, `Optional`, `EnumMap`/`TreeMap` analytics |
| 3 — File I/O, persistence, logging | `CsvIO` character streams, `BackupService` serialization, `AppLogger` (JUL), `AppConfig` properties |
| 4 — JDBC | SQLite schema, `PreparedStatement` everywhere, transaction in `RevisionService.recordRevision`, DAO pattern |

## Team GSK (3C33)

- Gaurish Narang (1024030485)
- Krishna Vig (1024031092)
- Sagar (1024030489)
