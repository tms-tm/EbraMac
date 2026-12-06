# Staff API (step S13)

Routes for the staff web screens (S14). Code: `src/backend/penreturn/StaffApi.java`. Every rule and role check is in `PenReturnApp`.

## Common rules

- Server on `127.0.0.1` only. `Host` must be `localhost:<port>` or `127.0.0.1:<port>`; an `Origin`, when sent, must match (else `403 forbidden`).
- Only `GET` and `POST`. Every `POST` needs `Content-Type: application/json` and a JSON object (send `{}` if there is nothing to send), at most 8 KB.
- Success: `200 {"ok":true,...}`. Error: `{"ok":false,"error":"code","message":"..."}`; show the message. Some errors add `group` (0-based pen group), `text` or `replacements`.
- Every route except login and logout needs the header `Authorization: Bearer <token>`. Without a good token even an unknown route answers `401`.
- One session on the server. A new login replaces it. 5 minutes without a request ends it. **Every authenticated request restarts that time, so a screen must not poll staff routes on a timer** (or must do its own idle logout).
- Keep the token in page memory (or `sessionStorage`), never in a URL.

| Status | `error` | Meaning |
|---|---|---|
| 400 | `validation`, `safety` (missing tick or notice), `needle_unsure`, `expiry_not_expired`, `expired_empty` | Bad input; nothing changed |
| 401 | `unauthorized`, `login_failed` | Go to login |
| 403 | `forbidden` | Role not allowed, or not a local page |
| 404 | `not_found` | No such route (signed in) |
| 405 / 413 / 415 | `method` / `validation` / `validation` | Wrong method, body over 8 KB, not JSON |
| 409 | `full`, `exists`, `needs_replacement` | A list or bin limit, file exists, bins must be replaced |
| 500 | `server` | Save or read failure; the message says if anything was recorded |

## Shapes

- **visit**: `{visitNo, language, looseNeedles, needleOnly, groups:[{needle:"YES|NO|UNSURE", penCount, condition:"EMPTY|PARTIAL|UNOPENED", expiryMonth:"YYYY-MM|UNREADABLE|NONE", reason}]}`. As input it is the `POST /api/visits` body; `language` defaults to `en`.
- **container**: `{id, type:"SHARPS|PENBODY", count, capacity, percent, warning:"OK|NEARLY_FULL|FULL", status:"ACTIVE|SEALED|COLLECTED", sealedDate}`
- **record** (15 fields): `{slipId, date, staffId, reason, condition, expiry, wastageCategory, needleCount, penBodyCount, needleAttached, sharpsContainerId, penBodyContainerId, counselled, action, aiUsed}`
- **incident**: `{incidentId, date, slipId, type, staffId, note}`
- **replacement**: `{type, oldId, newId, capacity}` (`oldId` may be null)

## Session

| Route | Body | Response | Errors |
|---|---|---|---|
| `POST /api/staff/login` | `{staffId, pin}` (4 digits) | `{token, staff:{staffId,name,role,permissions:[...]}}` | `login_failed` "Login failed" for wrong, unknown, inactive and locked (3 wrong tries lock the ID for 60 s) |
| `POST /api/staff/logout` | `{}` | `{}` | Needs no token: the patient start page calls it on load to end any session |

## Dashboard, visits, counselling (pharmacist)

| Route | Body | Response | Errors |
|---|---|---|---|
| `GET /api/staff/dashboard` (pharmacist, manager) | | `{containers:[active ones], warning, pending:[visit]}`; `pending` only for the pharmacist | |
| `GET /api/staff/visits` | | `{visits:[visit]}` today, oldest first | |
| `GET /api/staff/visits/{no}` | | `{visit}` | "No pending visit found." |
| `POST /api/staff/visits/{no}/preview` | `{visit?}` (the pharmacist's corrections; saved only by completing) | `{visit, records:[...], binCards:[{containerId,text}], requiredChecks:{...}, noticeRequired, replacements:[replacement], confirmReplace:[newId]}` | validation codes, `full` |
| `POST /api/staff/visits/{no}/complete` | `{visit?, checks:{needlesRemoved,needlesInSharps,penBodiesBagged,wholePenInSharps,visualInspection}, counselled (required boolean), aiQuestionsShown, sideEffectsNoticeAcknowledged, incidentNote, confirmReplace:[newId]}` | `{visitNo, records:[record], incidents:[incident], replacements:[replacement]}` | `safety`, validation codes, `full`, `server`; `needs_replacement` with `replacements` and `confirmReplace` unless `confirmReplace` lists exactly the planned new ids (nothing saved) |
| `POST /api/staff/walkin/preview` | `{visit}` | as preview | |
| `POST /api/staff/walkin/complete` | as complete, `visit` required | as complete; `visitNo` is the new number (may be null) | |
| `POST /api/staff/visits/{no}/cancel` | `{}` | `{}` | "No pending visit found." |
| `POST /api/staff/counselling/questions` | `{visitNo}` or `{visit, visitNo?, walkInRef?}` | `{source:"ai|checklist", questions:[...], warning}`; asks about all pen groups; the reply, rejection or failure is logged; a needles-only visit gets the checklist without an AI call | 400: "No pending visit found." (any `visitNo` that is not waiting today), the visit validation codes; 403 `forbidden` |

Send `aiQuestionsShown:true` only if `source` was `ai`. It is stored only when `counselled` is true, the visit has pens and the server's last AI answer in this session was for that visit (same `visitNo`, or same walk-in); completing or logging out forgets it. Call questions and complete with the same `visitNo`.

`walkInRef` is a random string (up to 64 characters) the page makes for each new walk-in and sends with its questions and `walkin/complete` calls. The server gives that walk-in one `V-nnn` number from the daily counter, at counselling or completion; without a ref every call is a new walk-in. The number is never a pending visit. The AI call can take about 13 s: show a waiting state.

## Returns and containers

| Route | Body | Response | Errors / role |
|---|---|---|---|
| `GET /api/staff/returns?slip=&from=&to=&reason=&page=1` | | `{total, page, pageCount, message, rows:[record]}` 10 per page, newest first | pharmacist, manager |
| `GET /api/staff/returns/{slip}` | | `{record, incidents:[incident]}` (full slip ID) | pharmacist, manager |
| `POST /api/staff/returns/{slip}/void` | `{cause}` (text, max 140; offer Wrong count, Wrong details, Duplicate, Other) | `{record}` | pharmacist |
| `GET /api/staff/containers` | | `{containers:[container]}` all | pharmacist, manager |
| `POST /api/staff/containers/{id}/seal` | `{}` | `{replacement: container}` (the ACTIVE bin) | pharmacist, manager |

## Pickups and reports (manager)

| Route | Body | Response | Errors |
|---|---|---|---|
| `POST /api/staff/pickups` | `{containerIds:[...], date?:"YYYY-MM-DD", contractor}` (irreversible: ask first) | `{manifestId, total, text}` | validation, `full` |
| `GET /api/staff/pickups` | | `{manifests:[{manifestId,date,type,contractor,staffId,total,containers:[{containerId,itemCount}]}]}` | |
| `GET /api/staff/pickups/{manifestId}` | | `{manifestId, text}` | |
| `GET /api/staff/contractors` | | `{contractors:[...]}` | |
| `GET /api/staff/reports/imports` | | `{files:[names in imports/]}` | |
| `POST /api/staff/reports/monthly` | `{month?:"YYYY-MM", overwrite?}` | `{file, text}` | `exists` (409, with `text`) |
| `POST /api/staff/reports/impact` | `{month?:"YYYY-MM"}` | `{month, generated, branch, costPerPen, costIsDefault, preventableRm, reviewRm, totalPens, lines:[{id, pens}], demo}`; lines are `PREVENTABLE`, `NEEDS_REVIEW`, `CLINICIAN`, `OTHER_REASON`, `EXPIRED_UNUSED`, `USED_UP`, `OTHER` and add up to `totalPens` (Java checks this); branch totals only; nothing is saved | the report routes' validation errors |
| `POST /api/staff/reports/export` | `{month?, overwrite?}` | `{file, text}` | `exists` (with `text`) |
| `POST /api/staff/reports/consolidate` | `{month?, files:[plain names], overwrite?}` | `{file, text}`; warnings are in the text; local data unchanged | `exists` (with `text`) |
| `POST /api/staff/reports/summary` | `{month?, files?:[plain names]}`; with `files` (may be empty) it summarises the consolidated report, without it the monthly report | `{summary: text or null, warning}`; `null` means show "Summary unavailable" under the report | the report routes' validation errors; 403 `forbidden` |

The summary is made only on request. The report is built again from the current data and files; only the month, branch ids, fixed codes and figures go to the AI (a branch id that is not 1-3 letters then 1-5 digits is sent as `UNLISTED-x`). Java refuses replies over 3 sentences or 80 words, markdown or links, numbers that are not in the figures, numbers written as words, percentages, unknown branch ids, comparisons with other months or years, advice on medicines and advice on how patients use pens. An accepted reply shows the real id in place of `UNLISTED-x`. Known limit: a figure that is in the report but attached to the wrong branch or category is not detected. Show an accepted one labelled "AI summary - check against the figures above". The AI call runs outside the app lock and can take about 13 s. No report file is written; the reply, rejection or failure is logged with slip ID `SUMMARY`.

## Administrator

| Route | Body | Response | Errors |
|---|---|---|---|
| `GET /api/staff/kpis` | | `{month, records, pens, looseNeedles, incidents, voided, aiReplies, aiFailures, pendingVisits, containers:[active]}` | |
| `POST /api/staff/kpis/summary` | `{}` | `{summary: text or null, figures: text or null, warning}`; `figures` is what the AI was given (only with a summary); `summary` `null` means show "Summary unavailable" under the figures | 403 `forbidden` |
| `GET /api/staff/users` | | `{users:[{staffId,name,role,status}]}` (never a PIN) | |
| `POST /api/staff/users` | `{name, role:"PHARMACIST|MANAGER|ADMIN", pin, pinAgain}` | `{staffId}` | validation, `full` |
| `POST /api/staff/users/{id}/deactivate`, `/reactivate` | `{}` | `{}` | not yourself; one active admin must remain |
| `POST /api/staff/users/{id}/reset-pin` | `{pin, pinAgain}` | `{}` | not your own |
| `GET /api/staff/ai-log?page=1` | | `{total, page, pageCount, entries:[{timestamp,slipId,inputSummary,reply}]}` 10 per page, newest first | |
| `GET /api/staff/integrity` | | `{files:[{file,valid,skipped}]}` | |
| `GET /api/staff/config` | | `{settings:[{key,value}]}` read only; secret values show `(hidden)` | |

The health summary (`kpis/summary`) is made only on request. Only figures go to the AI: the current month, the `kpis` counts, each active container's type, count and capacity, and each data file's valid and skipped line counts. No names, ids, settings, log text or record text. Java checks the reply like the report summary. Show an accepted one labelled "AI summary - check against the figures the AI was given, below", with `figures` under it headed "Figures the AI was given" (a later reading of the figures can differ: each summary adds a log line). The AI call runs outside the app lock; no record changes. The reply, rejection or failure is logged with slip ID `SUMMARY` and input `Health summary YYYY-MM`.

## Chatbot lines in the AI log and KPIs

Patient chat (`POST /api/chat`) logs use slip ID `CHAT`. `aiFailures` counts replies starting `FAILED:` (no key, HTTP error, timeout, no content) or `REJECTED:`. Replies starting `FIXED:` count as neither: urgent and referral texts, and the cases where the AI was not called (assistant busy, instruction sheet missing). A `NOT_COVERED` answer from the AI is logged as "Please ask the pharmacist." and counts in `aiReplies`.

## Patient voice (`POST /api/match`)

Patient route, no login. Same guards as every `POST` (local only, JSON, 8 KB). Code: `src/backend/penreturn/SpeechMatcher.java`; page side: `src/frontend/patient/app.js`.

| Body | Response | Errors |
|---|---|---|
| `{language:"en|bm", screen, transcript, confirming?}` | `{kind, id, text}` | 400 `validation`: unchecked or non en/bm language, unknown screen, empty transcript |

- `screen`: `start`, `mode`, `needle`, `count`, `state`, `year`, `month`, `reason`, `reason_empty` (empty pens), `more`, `loose`, `loose_only`, `summary`, `success`, `fail`, `chat` (Ask a question), and the dialogs `confirm` (start over), `remove`, `idle`. The option list of each screen is held by the server; the request cannot add to it.
- `kind`: `match` (apply `id`), `tap` (`submit`, `start_over`, `done`, `confirm_yes`, `remove_yes`: point at the button, never press it), `suggest` (the AI's pick: highlight it, apply only after a tap or "yes"), `confirm` / `dismiss` (answer to a suggestion, only with `confirming:true`), `one_step` (two commands at once), `urgent` (show `text`), `question` (`chat` only: send what was heard to `/api/chat`), `none` ("I didn't understand", change nothing).
- Java matches the whole utterance against English or Bahasa Melayu tables. The AI is asked only when nothing matches, on screens with something to pick: it gets the transcript with long numbers masked (7 or more digits, so every 9+ one), cut at 200 characters, and the screen's options without the tap-only ones. Anything but exactly one listed id or `NONE` is refused. At most 2 AI calls at a time, outside the app lock, at least 3 s apart and at most 3 a minute per screen; without an API key, or when throttled, the answer is `none` and nothing is logged.
- On `chat` only an utterance made wholly of back, repeat or start over is a command; anything else is `question`, and the matching AI is never asked. `urgent` is answered there only when the urgent words come after the first 200 characters, which the question would lose.
- `ai_log.txt` slip ID `AGENT`, summary `lang=.., screen=..`; the reply is the suggested id, `REJECTED:`, `FAILED:` or `FIXED:` (AI busy or answered `NONE`). What was said is never logged.
- `GET /api/state` gives `micLanguages`: the checked languages among en and bm, with or without an API key. The browser's speech recognition needs internet and may send audio to the browser vendor; PenReturn stores no audio. Known limit: a spoken name, or a number spoken as words, cannot be reliably masked.

