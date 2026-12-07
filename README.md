# PenReturn (EbraMac)

PenReturn records returns of injectable pens (such as insulin pens) and needles at one pharmacy computer. A patient enters what they are returning without giving a name or any identifier, a pharmacist checks the items and completes the return, a manager handles containers, pickups and reports, and an administrator manages staff accounts.

Built for the UM WIX1002 Fundamentals of Programming hackathon (healthcare track). Plain Java and the JDK's own libraries; the web pages are plain HTML, CSS and JavaScript with no build step.

## Quick start

With Java (JDK 11 or newer) installed, open PowerShell in the project folder, paste this line and press Enter:

```powershell
if (!(Test-Path config.txt)) { Copy-Item config.example.txt config.txt }; .\build.bat; .\run.bat --web
```

On macOS or Linux, open a terminal in the project folder and run:

```sh
sh build.sh && sh run.sh --web
```

Or, on any system, the plain commands (copy `config.example.txt` to `config.txt` first):

```sh
javac -encoding UTF-8 -d bin src/backend/penreturn/*.java
java -cp bin penreturn.Main --web
```

Then open the patient screen at <http://localhost:8080/> or the staff screen at <http://localhost:8080/staff/>. Press Ctrl+C to stop. With the sample data (`DEMO_DATA=true`, the default in `config.example.txt`) the staff login shows one button for each made-up account: pharmacist, manager and administrator.

**Testing without a technical background?** Follow the step-by-step [Quick test](docs/SETUP.md#quick-test-copy-and-paste-no-programming-needed), which also covers installing Java and the demo accounts.

## What each user can do

| User | Web | Console | Swing window |
|---|---|---|---|
| Patient (no login) | Guided return of up to 5 pen groups and loose needles, gets a visit number such as `V-014`; typed or spoken questions to the chatbot; voice input (English, Bahasa Melayu) | none | none |
| Pharmacist | Pending visits and walk-ins, safety ticks, counselling, complete or cancel, search, void, containers and sealing | same | same, plus the patient instruction sheet |
| Manager | Containers, pickups and manifests, search, monthly report, export, consolidation, AI summary | same | same |
| Administrator | Key figures, AI health summary, staff accounts, AI log, file integrity, configuration | same | same screens |

Staff screens are in English. Patient screens have English, Bahasa Melayu, Chinese and Tamil; only the languages listed in `CHECKED_LANGUAGES` are offered. `config.example.txt` lists all four so the demo shows them, but the Bahasa Melayu, Chinese and Tamil text are machine drafts that no fluent speaker has checked; for real patients, list only checked languages (the program's own default is `en`).

## Rules the program applies

- One record per group of pens that share needle answer, condition, expiry and reason.
- A pen is valid through the last day of its expiry month. Reason `EXPIRED` needs an expired date when the pharmacist completes the visit.
- Wastage category: empty pens are `UNAVOIDABLE`; partly used or unopened pens are `PREVENTABLE` (unexpired), `EXPIRED_UNUSED` (expired) or `PREVENTABLE (REVIEW)` (expiry unknown).
- A pen with the needle attached is never refused: it goes whole into the sharps container and an incident is recorded.
- Each completion needs hand-ticked safety checks. A side-effects return also needs the prescriber-referral notice acknowledged.
- One active container per type. A record is never split. When a visit does not fit, the pharmacist confirms the replacement; otherwise nothing is saved.
- Returns are voided, never edited or deleted, and only while their containers are still active.
- Costs are estimates (pens x `COST_PER_PEN`). Side-effect and dose-change returns are not priced.
- Returned products are never reissued.

## AI features and fallbacks

All calls go through `AIHelper.ask` to the API in `config.txt`, with a 5 s connect and 8 s read timeout.

| Feature | What the AI does | What Java checks | Without a usable reply |
|---|---|---|---|
| Counselling questions (pharmacist) | Writes 3 questions from reason, condition, expiry status and counts | Exactly 3 numbered questions, at most 25 words, no digits or units, no directive advice on dose, stopping, skipping or switching (English, Malay) | Fixed 5-step checklist (English) |
| Patient chatbot (English, Bahasa Melayu; typed or spoken) | Picks up to 3 line numbers from the instruction sheet; it writes no text the patient sees | Urgent, medical and off-topic questions are answered with fixed text before any AI call; the reply must be line numbers only | "The assistant is unavailable." with the instruction sheet |
| Report summary (manager) | Summarises the monthly or consolidated figures in at most 3 sentences, with one suggestion | Length, plain text, every number present in the figures, no month or year comparisons, no medicine advice | "Summary unavailable" under the unchanged report |
| Health summary (administrator) | Summarises the month's key figures and the data files' line counts in at most 3 sentences, with one suggestion | The same checks as the report summary | "Summary unavailable" under the unchanged figures |
| Loose patient speech (English, Bahasa Melayu) | Suggests one on-screen option when Java's own phrase tables find no match | Reply must be exactly one listed option or `NONE`; the patient confirms it | "I didn't understand"; touch always works |

The AI never saves, completes, voids or records anything. Shown replies, rejections and failures are logged in `data/ai_log.txt`; the chatbot logs a category instead of the question, and spoken words are never logged.

## Differences from the specification

[EBRAMAC_SPEC.md](EBRAMAC_SPEC.md) is the plan the program was built from. Where they differ, this README describes the code.

- Report summaries, the administrator health summary and the AI suggestion for loose speech go beyond the specification.
- The counselling filter is narrower than the specification, so that plain history questions pass.
- Staff voice commands are not built.

## Known limits

- The automated tests use a fake local AI server. Each AI feature was also called on the real ILMU model on 7 Dec 2026 ([docs/TEST_EVIDENCE.md](docs/TEST_EVIDENCE.md)), in English and Bahasa Melayu where the feature has both. Those were single tries, not a measured accuracy rate, and no pharmacist has reviewed the replies.
- Voice input is not verified with a real microphone. Speech recognition is the browser's: it needs internet and may send audio to the browser vendor. PenReturn stores no audio.
- The safety filters (urgent, medical and off-topic word lists, counselling advice filter, summary checks, number masking) are heuristics. They can miss things and can refuse harmless text.
- The summary check does not notice a correct figure attached to the wrong branch or category.
- Long numbers in typed or spoken patient text are masked before any AI call, but a spoken or typed name cannot be reliably removed.
- Bahasa Melayu, Chinese and Tamil wording has not been recorded as checked by fluent speakers. Accessibility has not been tested with older volunteers.
- Data is kept in text files. A save of several files writes temporary files first, but a crash between the renames can leave old and new files mixed.
- The software cannot check that needles were really removed; the pharmacist's inspection does.

## Design decisions and assumptions

See [docs/DECISIONS.md](docs/DECISIONS.md): needle guidance, the idle reset, how the impact figures work, what is assumed, what still needs a pharmacist's or waste officer's answer, and what was cut.

## Data

Pipe-delimited text files in `data/`:

| File | Fields |
|---|---|
| `users.txt` | `staffId\|name\|role\|pin\|status` |
| `containers.txt` | `containerId\|type\|capacity\|currentCount\|status\|sealedDate` |
| `returns.txt` | `slipId\|date\|staffId\|reason\|condition\|expiry\|wastageCategory\|needleCount\|penBodyCount\|needleAttached\|sharpsContainerId\|penBodyContainerId\|counselled\|action\|aiUsed` |
| `pickups.txt` | `manifestId\|containerId\|type\|date\|contractor\|staffId\|itemCount` |
| `incidents.txt` | `incidentId\|date\|slipId\|type\|staffId\|note` |
| `ai_log.txt` | `timestamp\|slipId\|inputSummary\|reply` |
| `pending.txt` | Today's pending visits. Created while running; not committed. |
| `instructions_en/bm/zh/ta.txt` | Patient instruction sheets |

Unreadable lines are skipped; for every file except `ai_log.txt` the program warns and keeps a copy of the file. Reports go to `reports/` (`monthly_YYYY-MM.txt`, `export_<branch>_<month>.txt`, `consolidated_YYYY-MM.txt`, `manifest_<id>.txt`).

### Sample data

The committed files are made-up records for demonstration: 24 returns for branch B101 (11 in October 2026, one of them voided; 10 in November; 3 in early December), 6 containers (per type one collected, one sealed, one active), 2 pickups, 3 incidents and 10 AI log lines. The AI log replies are canned text, not output of a real model.

`imports/export_B102_2026-11.txt` is a sample export from another branch (7 records, one voided) for the consolidation report for 2026-11.

## Tests

`SystemVerificationTest` runs 39 scenarios (numbered 1 to 40; there is no 8) and ends with a summary line. On 7 Dec 2026 it printed `VERIFICATION SUMMARY: 39 PASSED, 0 FAILED`. Run it with `.\test.bat` on Windows or `java -cp bin penreturn.SystemVerificationTest` anywhere, after building.

| Area | Scenarios |
|---|---|
| Return rules: wastage category, attached needle, expiry, reasons | 1, 2, 17 |
| Containers, capacity, replacement, pickups and manifests | 3, 18, 19, 22 |
| Text files: bad lines, backups, failed saves, ids, array limits, reload | 4, 12 to 16, 29, 37 |
| Pending visits, completing, cancelling, voiding, searching | 6, 7, 20, 21 |
| Reports, export, consolidation, manager impact figures | 23, 24, 39 |
| Staff accounts, roles, permissions, login lock | 25 to 28 |
| Web API: patient and staff routes, local-only guard, sessions, demo flag | 10, 11, 30, 31 |
| AI: missing key and fallback, counselling, chatbot, summaries, voice matching, Kenya's voice clips | 5, 9, 33 to 36, 38, 40 |
| App lock, start-up choice, console idle logout | 32 |

The AI scenarios use a fake AI server on this computer, so they check PenReturn's own rules (what is sent, what reply is accepted, what is logged, what happens on failure), not the real model's answers.

## Course constraints

- Records are stored in plain arrays with `int` counters; no list, map or set from the Java Collections Framework stores objects. `java.util.Arrays` is used to copy and sort arrays.
- `Staff`, `CollectionContainer` and `Report` are abstract classes with subclasses.
- `ContainerFullException`, `SafetyGateException`, `ValidationException` and `AIServiceException` are the custom exceptions.

## Layout

| Path | Contents |
|---|---|
| `src/backend/penreturn/` | All Java: rules, files, AI, web server, Swing and console |
| `src/frontend/patient/`, `src/frontend/staff/` | Web pages; they hold no business rules |
| `data/`, `imports/` | Data files and branch exports to consolidate |
| `docs/` | [Setup](docs/SETUP.md), [staff web API](docs/STAFF_API.md), [contribution rules](docs/CONTRIBUTING.md) |
