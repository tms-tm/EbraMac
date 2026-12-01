# PenReturn: implementation specification

Date of interview: 1 Dec 2026. Deadline: 11:00 pm, 10 Dec 2026. Source briefing: `GRILLME.md`.

How to read this file:

- Where this file and the current code differ, **this file wins**.
- Rules marked **[FILL]** were not asked in the interview. They were added so the feature set can be built without further questions. The team should check them (all are listed again in section 9).

## 1. Hard constraints

- All logic, file I/O and exceptions are Java. The web frontend holds no business logic.
- A GUI is required. The console is a second frontend.
- At least 10 classes. Cover Java topics from Weeks 1 to 10.
- No Java Collections for storing objects: plain arrays, an int counter, and loops for search, add and delete.
- All data is saved to `.txt` files and reloaded on restart. Reports are saved to files.
- Every AI request goes through `AIHelper.ask(String prompt)` with `HttpURLConnection`. JSON is built and parsed with String methods. The key is in `config.txt`, never in source or Git.
- A missing key or internet raises `AIServiceException`, caught with a clear fallback. The rest of the program keeps working.
- Every AI reply shown to a user is logged.
- Invalid input never crashes the program.
- Zip name: `GroupNo_TrackNo_ProjectName`.

## 2. Decision log

| # | Question | Answer | Reason |
|---|---|---|---|
| 1 | One return or many? | One record per group sharing reason, condition and expiry status; up to 5 groups under one visit number | One record cannot hold mixed values |
| 2 | Counting units | Needle and pen counts independent; sharps counts "sharps items"; attached-needle pens are a separate group; needle-only returns allowed | Every count has one unit |
| 3 | Expiry and reason | Month/year picker or "unreadable"; status derived; `EXPIRED` reason needs `EXPIRED` status at completion | Stops contradictory records |
| 4 | Container selection | Auto-pick, never split a record, pharmacist confirms replacement, all-or-nothing | Records match physical bins |
| 5 | Patient versus pharmacist | Patient enters details; pharmacist corrects, checks safety, completes; pending lasts one day; check-in code replaced | Anonymity; pharmacist owns safety |
| 5a | Follow-up question bank | Removed | Free-text health details; not required |
| 5b | Where is the patient screen? | Pharmacy computer only (phones considered and rejected) | Voice works; staff pages not reachable from other devices |
| 6 | Voice agent | Fixed command list per role; patient speech uses no AI; high-impact actions need a tap | Misheard speech cannot change data alone |
| 7 | Voice chatbot | Return-process questions only, from placard text; English and Bahasa Melayu | Narrow, checkable replies |
| 8 | Counselling and notes | Once per visit, optional; side-effects notice acknowledged; only incident note; 9+ digit numbers blocked | Truthful records, no identifiers |
| 9 | Patient tracking | Fully anonymous (already decided) | Privacy |
| 10 | Delete and void | Void while all containers are `ACTIVE`; only pending visits truly deleted; no editing | Audit trail and correct counts |
| 11 | Search | Slip ID, date or range, reason | Covers lookup and void |
| 12 | Pickups | Manager; sealed containers of one type per manifest; irreversible | Separate contractors |
| 13 | Monthly report | Selectable month; clinician-related pens not priced | Clinical decisions are not waste |
| 14 | Consolidation | Report only; merge removed | Merging breaks container counts |
| 15 | Admin | Add, deactivate, reactivate, reset PIN; other things view-only | Access control only |
| 16 | Accessibility | All rules mandatory with measurable targets and volunteer test | "Accessible" can be checked |
| A | Frontend | Web, with checkpoint on 3 Dec; Swing fallback | Voice and large screens |
| B | Console scope | All staff features; no patient screen or voice | Meets Scanner menu need |
| C | Dashboard, bins, data | 80% / 100% warnings, bin cards, regenerated sample data | Clear and consistent |

## 3. Frontends and platform

- `PenReturnApp` is the single backend entry point for both frontends.
- `config.txt` `FRONTEND=WEB|CONSOLE` selects one. `UI_MODE=UNICODE|ASCII` affects only console drawing.
- `data/app.lock` refuses a second running copy. After a crash it can be cleared with confirmation.
- Web: HTML/CSS/JS served by `com.sun.net.httpserver`, bound to `127.0.0.1` only. Target browsers: Chrome and Edge.
- The AI call never blocks the screen; show a waiting state.
- `Staff` does not depend on `ConsoleUI`. `Pharmacist`, `PharmacyManager` and `Administrator` override methods that return menu items and permissions. The backend checks permission on every action.
- **Checkpoint, end of 3 Dec:** on the demonstration computer, submit a return in the browser, complete it through Java, restart and reload it; try English and Bahasa Melayu speech recognition.
  - Web route fails: use Swing; drop voice, chatbot and agent; keep the guided return and large screens.
  - Only speech fails: keep web, drop voice.
- **Build order:** returns, containers, pickups, reports, staff; then AI counselling; then agent; then chatbot. Cut the chatbot first, then the agent.
- Staff screens are in English. **[FILL]**

## 4. Features and screens

### 4.1 Start page

| Item | Behaviour |
|---|---|
| Inputs | Large "Return pens" button, "Ask a question" button, small "Staff login" button, language choice |
| Rules | Returning here logs out any staff session |
| Errors | If the server is unreachable: "Please see the pharmacist." **[FILL]** |

### 4.2 Patient guided return (no login)

One decision per screen. No typing.

| Step | Input | Validation |
|---|---|---|
| Language | en, bm, zh, ta | Only checked languages are shown |
| Needle attached? | Yes / No / Not sure (per group) | Required |
| Pen count | Large number buttons or stepper | 1–20 per group |
| Pen state | Empty / Partly used / Unopened | Required |
| Expiry | Month and year, or "I can't read it" | Skipped for Empty |
| Reason | One of five | `EXPIRED` not offered for Empty; `EXPIRED` with a not-yet-expired date: "Check the date or choose another reason" |
| More groups? | "Do you have other pens that are different?" | Maximum 5 groups |
| Loose needles | Number, asked once per visit | 0–100; the visit needs at least 1 item |
| Needle-only visit | "I only have needles" path **[FILL]** | 1–100 needles |
| Summary | Correct any entry, then Submit (tap) | |

- Any `SIDE_EFFECTS` group shows the fixed prescriber-referral notice.
- Guidance shown: keep needles in a rigid container and hand everything to the pharmacist.
- Output: a large visit number (such as `V-014`), shown until "Done" or for 60 seconds.
- Errors: 50 pending visits already **[FILL]** → "Please see the pharmacist." Save failure → same message, no visit number.
- "Start over" needs a tap.
- Idle: warning after 60 s, reset 30 s later, unsubmitted input cleared.

### 4.3 Staff login

| Item | Behaviour |
|---|---|
| Inputs | Staff ID, 4-digit PIN |
| Errors | Wrong, unknown and inactive all show "Login failed" |
| Lock | 3 wrong attempts lock that ID for 60 s |
| Session | Auto logout after 5 minutes idle. Never by voice |

### 4.4 Pharmacist

**P1 Dashboard.** Pending visits for today, both active containers with fill level, warnings, buttons for new walk-in, search and containers. Warnings: below 80% "OK", 80–99% "Nearly full", 100% "Full", each with words, icon and colour. Shown after login and after each completed visit.

**P2 Open pending visit / walk-in return.**

- Input: visit number, or "New walk-in" (same fields as 4.2; walk-in also gets a visit number **[FILL]**).
- The pharmacist may correct any field and add or remove groups **[FILL]**.
- "Not sure" must be resolved to Yes or No.
- Error: unknown visit number → "No pending visit found."

**P3 Safety checks** (ticked by hand, never by voice).

- Groups without attached needles, and loose needles: needles removed; needles in rigid sharps container; pen bodies bagged and dry; pharmacist visual inspection.
- Attached-needle groups: whole pen placed in rigid sharps container; visual inspection done. Optional incident note (max 140 characters) beside the notice "Do not enter names or personal details."
- Never refuse an attached-needle pen.
- Errors: missing tick → `SafetyGateException`; note with 9+ digits → `ValidationException`.

**P4 Counselling** (once per visit).

- If any group is `SIDE_EFFECTS`, the referral notice must be acknowledged first.
- Choose counselling Yes or No. Saved as `counselled` on every record.
- If Yes, optional "Get 3 questions" (AI, section 5.7).
- Accepted AI questions shown → `aiUsed=Y`. Failure or rejection → show the hardcoded 5-step checklist, `aiUsed=N`, log it.

**P5 Bin cards and complete.**

- Card per bin with ID: "SHARPS bin: loose needles and whole pens with needles attached"; "PEN BODY bin: pens with needles removed, bagged and dry".
- If a record does not fit: "Container X can't fit these items. Replace it, then confirm."
- "Complete visit" needs a tap.
- Output: slip IDs, container IDs, wastage category per record; updated dashboard.
- Errors: `EXPIRED` reason without `EXPIRED` status → `ValidationException`; replacement declined → nothing saved, visit stays pending; record larger than a whole container → `ContainerFullException`; save failure → visible error, nothing changed.

**P6 Cancel pending visit.** Tap to confirm; the visit is deleted.

**P7 Search and record detail** (section 5.6).

**P8 Void** (from record detail, never by voice).

- Input: cause (wrong count, wrong details, duplicate, other) and a confirm tap.
- Allowed only if every container holding the record's items is `ACTIVE`.
- Errors: sealed or collected container, or already voided → `ValidationException`.

**P9 Containers.** View all; seal a non-empty `ACTIVE` container (tap). Error: empty container → `ValidationException`.

### 4.5 Manager

**M1 Dashboard.** Containers with fill levels and warnings (same levels as P1).

**M2 Containers.** As P9.

**M3 Record pickup.**

| Item | Rule |
|---|---|
| Inputs | One or more `SEALED` containers of one type; date (default today); contractor (pick earlier name or type) |
| Validation | Date not in the future and not before any sealed date; contractor 1–60 characters, pipes become `/`, 9+ digits rejected |
| Confirm | Screen states it cannot be undone (tap) |
| Output | Containers become `COLLECTED`; item counts copied; `reports/manifest_<manifestId>.txt` with manifest ID, date, contractor, staff ID, containers, counts, total |
| Errors | Non-sealed, mixed types, none selected or bad date → `ValidationException` |

**M4 Pickup history.** List of manifests.

**M5 Search.** As P7, without void.

**M6 Monthly report** (section 5.8).

- Input: a month with data or the current month.
- Output: on screen and `reports/monthly_YYYY-MM.txt`; overwrite needs confirmation.
- Errors: future month → `ValidationException`; empty month shows zeros; write failure shows an error.

**M7 Export and consolidation** (section 5.9).

### 4.6 Administrator

Cannot create returns, void, seal or record pickups. No voice.

**A1 KPIs.** Current month: records, pens, loose needles, incidents, voided records, AI replies shown, AI failures. Also pending visits and current container fill.

**A2 Staff management.**

| Action | Inputs and validation |
|---|---|
| Add | Name 2–40 characters, no pipes or 9+ digits; role; PIN of 4 digits entered twice. ID generated. Maximum 50 accounts |
| Deactivate / reactivate | Not yourself; at least one active administrator remains |
| Reset PIN | New PIN entered twice |

PINs are never displayed. Staff cannot change their own PIN. Errors → `ValidationException`.

**A3 AI log.** Newest first, 10 per page.

**A4 File integrity.** Valid and skipped line counts per data file.

**A5 Configuration.** Read-only, API key hidden.

### 4.7 Console frontend

Includes login, walk-in returns, complete and cancel pending visits, counselling, void, search, sealing, pickups, monthly report, export, consolidation and all administrator features. Excludes patient screen, chatbot and voice. Same validation, permissions and saving as the web frontend.

## 5. Business rules

### 5.1 Reasons, expiry and wastage

- Reasons: `SIDE_EFFECTS`, `DOSE_CHANGE`, `EXPIRED`, `NO_LONGER_NEEDED`, `OTHER`.
- Condition: `EMPTY`, `PARTIAL`, `UNOPENED`.
- A pen is valid through the last day of its expiry month, compared with the return date. Status: `UNEXPIRED`, `EXPIRED`, `UNKNOWN`.
- `EMPTY` → status `UNKNOWN`, expiry not asked.
- `EXPIRED` reason requires `EXPIRED` status. A patient may submit it with an unreadable date; the pharmacist must enter the date or change the reason before completion.
- Other reasons may have expired pens.

| Condition | Expiry | Wastage category |
|---|---|---|
| EMPTY | any | `UNAVOIDABLE` |
| PARTIAL / UNOPENED | UNEXPIRED | `PREVENTABLE` |
| PARTIAL / UNOPENED | EXPIRED | `EXPIRED_UNUSED` |
| PARTIAL / UNOPENED | UNKNOWN | `PREVENTABLE (REVIEW)` |

Returned products are never reissued.

### 5.2 Counting

- Sharps unit: 1 loose needle, or 1 whole pen with needle attached. Label: "sharps items".
- Pen-body unit: 1 pen with no needle attached.

| Record type | needleCount | penBodyCount | Sharps adds | Pen-body adds | action |
|---|---|---|---|---|---|
| Normal group | loose needles if it carries them, else 0 | n | needleCount | n | `RECYCLED_POLYMER_STREAM` |
| Attached group | n | n (pens returned) | n | 0 | `BIOHAZARD_WHOLE_PEN_SHARPS` |
| Needle-only | n | 0 | n | 0 | `SHARPS_ONLY` **[FILL]** |

- Loose needles are stored on the first record without attached needles. If there is none, a needle-only record is created.
- Needle-only: `reason`, `condition`, `expiry` = `N/A`; wastage `UNAVOIDABLE`.
- Attached record: `needleAttached=Y`, `penBodyContainerId=N/A`, and one `NEEDLE_ATTACHED` incident. Pen-body totals exclude it.
- No pen-body items → `penBodyContainerId=N/A`. No sharps items → `sharpsContainerId=N/A`.

### 5.3 Pending visits

- State `PENDING` until completed or cancelled; both remove it from `pending.txt`.
- Visits from an earlier day are deleted at startup or on the first action of a new day.
- Numbers restart at `V-001` daily and are not reused within a day.
- No name, NRIC, prescription number or patient free text.

### 5.4 Containers

- Exactly one `ACTIVE` container of each type. The system selects it.
- A record is never split. Records of one visit may go to different containers.
- Space for the whole visit is checked and every replacement confirmed before anything is saved.
- Replacement: seal old with today's date; create a new `ACTIVE` one of the same type and capacity.
- Exactly full stays `ACTIVE` until the next item or a manual seal. Manual seal also creates the replacement.
- Status flow: `ACTIVE` → `SEALED` → `COLLECTED`.
- Capacities: `SHARPS_CAPACITY=150`, `PENBODY_CAPACITY=100`. Below 100 → warning and default used. Capacity changes apply to the first container created; replacements copy the old capacity. **[FILL]**

### 5.5 Void

- Set `action=VOIDED`; keep all 15 fields; never reuse the slip ID.
- Subtract the record's items (table 5.2) from its containers.
- Add a `VOID` incident with slip ID, staff ID and cause.
- Original incidents stay; reports exclude needle incidents of voided records.
- Other records of the visit are unaffected. Correction = void, then new walk-in.
- Containers, pickups, incidents, staff accounts and AI logs are never deleted.

### 5.6 Search (pharmacist, manager)

- Full slip ID or last number (`15` → `B101-RET-0015`); a day or from–to range; a reason; range plus reason.
- Newest first, 10 per page: slip ID, date, reason, condition, expiry, counts, "Voided" label. Detail shows all 15 fields and linked incidents.
- Needle-only records match date searches, not reason searches.
- "No returns found." Bad ID, impossible date or reversed range → `ValidationException`.

### 5.7 AI

Common rules:

- Three tasks, all through `ask(String)`. Task instructions are part of the prompt. Remove the `|||SYSTEM_OVERRIDE|||` hook.
- Timeouts: 5 s connect, 8 s read. A null or missing `content` is a failure.
- Never send names, notes or identifiers. Mask 9+ digit numbers (spaces or dashes allowed) in chat text and transcripts. Do not store audio.
- AI must never advise on dose changes, stopping, skipping or switching. The check matches word forms (increas, decreas, reduc, adjust, stop, skip, switch) and Bahasa Melayu equivalents, not five exact words. **[FILL]**
- Log every shown reply, rejection and failure.

**Counselling**

- Input: reasons, conditions, expiry statuses, counts only.
- Accept exactly 3 lines numbered 1 to 3, each at most 25 words **[FILL]**, with no advice words.
- Fallback: hardcoded 5-step checklist.

**Voice agent**

| Role | Commands | Tap required |
|---|---|---|
| Patient | choose language, option name, number, next, back, repeat, start over | submit, start over |
| Pharmacist | open dashboard, open pending visit *n*, start return, fill current field, next, back, repeat, seal *container* | complete, cancel, seal |
| Manager | open containers / pickups / reports, choose month, generate report, start pickup, fill contractor, back, repeat | record pickup |
| Administrator | none | all |

- Patient speech: Java matches it to on-screen options; no AI. No match → re-read the options.
- Staff speech: exact match first, then AI, which must return exactly one listed command with its argument.
- Backend checks list, role and current screen. Otherwise: "I didn't understand", list options, change nothing.
- Never by voice: login, PINs, safety checks, void.
- Mic button toggles listening; off on tap, screen reset or logout. No wake word. Paused while the system speaks.
- Two commands at once: "One step at a time, please."

**Chatbot** (patient only; button on start page and in the return; closing returns to the same step)

- Topics: how to return pens, storing and handling needles at home, what happens to returned items, where to go.
- Facts only from `instructions_<lang>.txt`; otherwise "Please ask the pharmacist."
- Dosing, diagnosis, medication change, side-effect and off-topic questions get a fixed referral. Java checks before and after the AI call.
- Urgent words (needle injury, fainting, chest pain, low blood sugar, bleeding and Bahasa Melayu equivalents) skip AI: "Tell the pharmacist or pharmacy staff now."
- Question max 200 characters, single turn, no history. Reply plain text, max 3 sentences and 60 words.
- No key or internet: show placard text with "The assistant is unavailable."

**Languages:** voice, chatbot and agent in English and Bahasa Melayu. Mic hidden for Chinese and Tamil.

### 5.8 Monthly report

- Records, pens, loose needles; totals by wastage category and by reason. Voided records excluded from all totals; their number is shown.
- Cost (RM **[FILL]**) = pens × `COST_PER_PEN`, labelled an estimate; partial pens at full price.

| PREVENTABLE or REVIEW pens | Priced? |
|---|---|
| `NO_LONGER_NEEDED` or `OTHER`, unexpired | Yes, "preventable" |
| `NO_LONGER_NEEDED` or `OTHER`, unknown expiry | Yes, separate "needs review" line |
| `SIDE_EFFECTS` or `DOSE_CHANGE` | No, "clinician-related" |

- Pickups in the month; current fill levels labelled "as of report date".
- Needle-attached incidents, voided count, counts of `counselled=Y` and `aiUsed=Y` records.

### 5.9 Export and consolidation (manager)

- Export one month to `reports/export_<branch>_<YYYY-MM>.txt`: header `BRANCH|MONTH|RECORD_COUNT`, then 15-field lines, voided included.
- Import up to 5 files from `imports/`. Report only; local data never changes. Remove the merge option.
- Combine this branch's month with imports; totals per branch and overall, using 5.8.
- Skip malformed lines with line number and reason; count duplicate slip IDs once.
- Reject a file with bad header, wrong month, own branch ID or repeated branch; keep processing others. Warn on header count mismatch.
- Output on screen and `reports/consolidated_YYYY-MM.txt` (overwrite after confirmation).

### 5.10 Accessibility (patient screens, mandatory)

- Body text ≥ 20 px, headings ≥ 28 px, buttons ≥ 64 px high, text contrast ≥ 7:1.
- One decision per screen; Back and Home fixed; no typing needed to complete a return (chat typing is optional).
- Never colour alone. Usable at 150% zoom.
- Idle timer pauses while the system speaks or while speech is being heard (not merely because the mic is on). **[FILL]**
- All four languages work for touch. A fluent speaker checks each; an unchecked language is hidden.
- The full flow works with the mic blocked or internet off.
- Test: 2–3 older volunteers each try one return unaided; record completion, time and sticking points, no personal data. Pass: at least 2 finish unaided. Fix repeated problems.

## 6. Data files

All pipe-delimited in `data/`. Pipes in input become `/`. Dates are `YYYY-MM-DD`.

| File | Format |
|---|---|
| `users.txt` | `staffId|name|role|pin|status` (`PHARMACIST`/`MANAGER`/`ADMIN`; `ACTIVE`/`INACTIVE`; 4-field lines load as `ACTIVE`) |
| `containers.txt` | `containerId|type|capacity|currentCount|status|sealedDate` (`-` if not sealed) |
| `returns.txt` | `slipId|date|staffId|reason|condition|expiry|wastageCategory|needleCount|penBodyCount|needleAttached|sharpsContainerId|penBodyContainerId|counselled|action|aiUsed` |
| `pickups.txt` | `manifestId|containerId|type|date|contractor|staffId|itemCount` (one line per container) |
| `incidents.txt` | `incidentId|date|slipId|type|staffId|note` (type `NEEDLE_ATTACHED` or `VOID`; void cause in note) |
| `ai_log.txt` | `timestamp|slipId|inputSummary|reply` (newlines as `;;`) |
| `pending.txt` **[FILL]** | First line `COUNTER|date|lastNumber`. Then one line per group: `visitNo|date|language|looseNeedles|groupNo|needle|penCount|condition|expiryMonth|reason`. `needle` = `YES`/`NO`/`UNSURE`; `expiryMonth` = `YYYY-MM`/`UNREADABLE`/`NONE`. Needle-only visit: one line, `groupNo=0`, other group fields `N/A` |
| `instructions_en/bm/zh/ta.txt` | Plain-text patient placards |

- `ai_log.txt` slipId column: `YYYYMMDD-V-nnn` for counselling, `CHAT` for chatbot, `AGENT` for the agent **[FILL]**. Failures and rejections: reply starts `FAILED:` or `REJECTED:`.
- IDs: `B101-RET-0001`, `B101-INC-0001`, `B101-MAN-0001`; containers `SC-B101-01`, `PC-B101-01`. New ID = highest existing number + 1 **[FILL]**. Staff: role letter (`S`, `M`, `A`) + next number **[FILL]**.
- Saving: immediately after each change; write temp file then rename; report errors. For a change spanning files, write all temp files before renaming any; on failure restore memory **[FILL]**.
- Malformed lines: skip, count, warn; back up the file before first overwriting it **[FILL]**.
- Missing files: create empty ones and one active container of each type.
- `config.txt`: `API_KEY`, `API_URL`, `MODEL`, `BRANCH_ID`, `COST_PER_PEN`, `FRONTEND`, `UI_MODE`, `USE_COLOR`, `SHARPS_CAPACITY`, `PENBODY_CAPACITY`, `PENBODY_STREAM`. Remove `VOICE_ENABLED` and `MAX_STORAGE_DAYS` if unused **[FILL]**. Update `config.example.txt`.
- Sample data: newly generated and reconciled, with one pharmacist, manager and administrator, one sealed container of each type, active containers, and records from two months; matching pickups, incidents and AI log.

## 7. Exceptions

| Exception | Raised when | Handling |
|---|---|---|
| `AIServiceException` | No key or internet, timeout, HTTP error, unparsable or rejected reply | Fallback, log, continue |
| `ContainerFullException` | A record exceeds a whole container; items would be added past capacity | Message; nothing saved. Normal "doesn't fit" becomes the replacement prompt |
| `SafetyGateException` | A required safety tick is missing; side-effects notice not acknowledged **[FILL]** | Stay on screen |
| `ValidationException` (new) | Bad or missing input; expiry/reason conflict; 9+ digits in note, contractor or name; invalid void, seal, pickup, search, month or staff action; permission or screen mismatch; array limit reached | Plain message; nothing changes |

Array limits **[FILL]**: staff 50, pending visits 50, groups per visit 5, returns 2000, containers 200, pickups 500, incidents 1000, consolidation records 1000.

## 8. Code changes required

- Remove `PatientCheckIn`, `FollowUpBank`, their `FileManager` code and tests, and the `patient_checkins` entry in `.gitignore`. Add `PendingReturn`.
- Add `ValidationException` and the web server and frontend (`src/frontend`); update `build.bat` and `run.bat`.
- Apply sections 5.7 (AI hook, filter, parsing), 5.8 (cost) and 5.9 (no merge); split `UI_MODE`.
- Replace in-place file writes with temp-then-rename.
- Tests must exercise the intake, void, pickup and report workflows and fail without needing `-ea`.
- Git-ignore `data/app.lock` and `config.txt`.

## 9. Still undecided or unverified

**Check with the lecturer**

- Browser frontend counts as the required GUI, and a console second frontend is acceptable.
- Whether deleting pending visits satisfies the "delete with loops" requirement (saved returns are only voided).
- The Week 1–10 topic list (not provided).

**To do or test**

- 3 Dec checkpoint: web flow and speech recognition. Browser speech recognition may need internet and may send audio to the browser vendor; confirm and word the privacy statement accordingly.
- Whether the configured AI model handles Bahasa Melayu.
- Write placard texts, the 5-step checklist translations, Bahasa Melayu voice phrases and urgent words; find fluent checkers.
- Find 2–3 older volunteers.
- Research document mismatches (`SPEECH_API_KEY`, pickup fields and roles, "text-menu" wording, three versus four bullets, AI logging location, unverified Corbett & Weber reference) and the README's unsourced UMMC claim.

**Team to confirm: [FILL] items**

Staff screens in English; server-unreachable message; needle-only patient path; pharmacist adding or removing groups; walk-in visit numbers; 50 pending limit and other array limits; `SHARPS_ONLY` action; advice-word forms; 25-word counselling limit; RM currency; idle-timer pause rule; `pending.txt` format; AI log references; ID generation; multi-file saving and malformed-file backup; removing unused config keys; safety exception for the unacknowledged notice.
