# Design decisions, assumptions and open questions

Written 6 Dec 2026 for the WIX1002 FOP Hackathon (Track 3: Healthcare). PenReturn is a student prototype. It is not affiliated with, or endorsed by, UMMC/PPUM, MyMediSAFE, MPS, MOH or any pen maker.

## Position

PenReturn is a counter-side data and safety layer that could support an existing pen-return programme. It is not a rival scheme. No programme names or logos appear on any screen; they appear only here and in the pitch, as context.

## What changed and why

| Area | Decision | Why |
|---|---|---|
| Needles | Before any pen question, the patient screen teaches "take the needle off at home, put it in your sharps container". A pen with its needle still on is a handled exception: keep the cap on, don't put it in the box, show the pharmacist. | Every scheme we could check teaches removal first (sources below). The Java side already handles attached needles: the whole pen goes to sharps and an incident is logged. |
| Loose needles | Neutral wording only: "If you brought needles, tell the pharmacist." The old line "Give everything to the pharmacist" is gone. The count is still asked. | Nobody has confirmed whether a counter may take loose sharps from the public. The screen must not promise it. |
| Idle reset | Warning after 90 s (120 s on the ticket screen), then 30 s to answer. The warning is spoken where the browser has a voice, and the countdown stands still while it speaks, plus 3 s after. Buttons: "I need more time" (large) and "Clear the screen now". The ticket no longer clears itself without a warning. | A half-finished return must not be finished by the next person. The ticket shows that someone returned insulin pens. The pharmacist still has time to read the number, and it is also in the staff queue. |
| Ticket | A serrated paper ticket: the day's number very large, the date, "Show this number to the pharmacist", needle guidance, "No name or IC number is kept with this ticket". | Nothing about the pens is repeated on the ticket. |
| Touch | Nothing depends on hover. Targets are at least 64 px (about 18 mm on the assumed screen), with about 28 px (about 8 mm) between choices. Pressing a card shows a press. | The counter may have a touch screen or a mouse. Spacing matters as much as size. |
| Impact (manager) | Leads with "Estimated preventable medicine loss" in RM and pens, then "Needs review" as an upper bound, then an explicit "Not counted" line for clinician-related returns. Then how it is worked out, a plain bar breakdown, and a table where every pen is in exactly one line, adding up to the total. Print button. | Java works out every figure (`POST /api/staff/reports/impact`) and refuses to answer if the lines do not add up. Test scenario 39 checks this on the sample data. Branch totals only. |
| Expired, never used | Shown on its own line, not priced. | The app does not record whether stock, prescribing or the patient caused it, so calling it preventable would be a guess. |
| Demo data | `DEMO_DATA=true` puts "Sample data: made up for demonstration" on every staff screen and printout. The patient screen never shows it. | Honesty in the demo. |
| Words | Patients never see RM or the word "waste", including in the instruction sheets. The word "savings" appears nowhere: returned medicine is never reissued, so nothing is saved. | The brief. |
| Design system | One token file (`/tokens.css`): one palette, Atkinson Hyperlegible bundled locally (OFL licence in `src/frontend/patient/fonts/`), one die-cut header edge. Patient: whiteboard dots, sticker cards, the mascot. Staff: the same tokens, flat, no mascot. | The brief. |
| Fonts for zh and ta | Atkinson covers Latin only. Chinese falls back to Microsoft YaHei or Noto Sans SC, Tamil to Nirmala UI or Noto Sans Tamil. Both get larger text (24 px) and line height 1.6. | These fonts ship with Windows; bundling Noto would add several MB. |
| Look and mascot | A calm paper comic, in the spirit of papercraft games: sky-blue paper, answer cards as paper cutouts with an ink line and a paper shadow, one comic panel per step where the mascot asks the question in a speech bubble (the bubble holds the page heading), halftone shading in one corner, a taped note for the needle card and a stamped ticket number. Tilt is kept under 1 degree and only on the paper, never on text. The mascot is Kenya, the PenReturn team's rhinoceros hornbill (from the Ystan35/repopo design mocks), redrawn here as flat SVG paper cutouts with five still poses: idle, wave, point, think, cheer. One pop-up entrance per screen, off under reduced motion; nothing loops. Hidden from screen readers; no screen depends on it. Staff screens use the same ink and paper but stay flat: no mascot, no tilt, no halftone. | The brief asked for a comic, papercraft feel that still fits a calm counter for older users. |
| Icons | Line icons in SVG. The one emoji (the warning sign in the chatbot) was replaced. | The brief. |

## Assumptions (to replace with real answers)

- **Price.** RM18.50 per pen is a flat placeholder, not a hospital, MOH or supplier price. Partly used pens count at the full price.
- **Timings.** 90 s, 120 s and 30 s are guesses to test with older users.
- **Screen.** The px-to-mm figures assume a 21-24" 1080p screen at 100% zoom (about 3.6 px per mm). Measure on the real counter screen.
- **Speech.** The spoken warning only works when the browser has a voice for the language. Chinese and Tamil voices may be missing. Without one, the warning is on screen only.
- **Translations.** BM, Chinese and Tamil are machine drafts awaiting native review. `CHECKED_LANGUAGES=en` stays the real-use default; the config file shows the line that turns on all four for a demo.
- **Ticket privacy.** We assume the counter screen faces the patient and is not visible to the queue. Not checked.

## Ask a pharmacist or the hospital waste officer

1. May the counter receive loose used needles from the public at all? If yes, in what container, and who signs for it?
2. Is a pen with its needle still attached handled at the counter, and how (whole into the sharps bin, as the app records now)?
3. Which scheduled-waste rules apply to pen bodies and sharps returned at the counter? Nothing here claims compliance; the 2009 clinical-waste guidelines we found do not cover public take-back.
4. What price per pen should the estimate use, and should it differ by product?
5. Would the programme want pen design or material recorded? (See "Cut".)
6. Is "Clinician-related" the right word for side effects and dose changes, and should they be excluded as they are now?

## Test with older volunteers (nobody has yet)

- Do they notice and understand the needle-first card before choosing?
- Is 90 s enough between steps? Do they understand the warning and find "I need more time"?
- Can they read the ticket number from their normal distance, and do they know what to do with it?
- On the real screen: are the cards big enough and far enough apart for their fingers?
- Does Kenya help, distract, or go unnoticed? Does the speech bubble make it clearer who is asking?
- With a native speaker: do the BM, Chinese and Tamil texts read naturally?

## Cut, or left for the roadmap

- **Pen design and material capture.** It would need a change to the record file format, a patient question with product pictures (trademark and art issues) and new tests. It is also not verified that the programme asked for it (we could not find it in its public material). Roadmap.
- **"Your number was shown to the pharmacist" after a reset.** Cut: showing it on the start screen would tell the next person that the previous one returned pens.
- **A visible countdown number** on the warning. Cut: the spoken and written warning is simpler.
- **Swing window redesign.** Not touched; the hackathon requires the HTML/CSS/JS screens. The instruction sheets it shares did change.
- **Mascot animation beyond the single pop-up entrance.** Cut by design.
- **Kenya's original raster art.** Not shipped: it is marked reference only in the source repo, so the poses were redrawn as SVG.

## Sources checked (6 Dec 2026)

- Sanofi Singapore, SoloStar Reborn: remove the needle into a sharps bin and return the empty pen at listed hospital or polyclinic pharmacies. Verified on campus.sanofi (sg/patient-support/resources-and-tools/solostar-reborn).
- UK PenCycle (Novo Nordisk pens): remove the needle and dispose of it separately before packing pens. Verified only through retailer pages (Chemist-4-U, Boots), not Novo Nordisk's own site.
- UMMC/PPUM Diabetic Pen Return Program: exists, run with Pharmacy, the Diabetic Care Unit and the Paediatric Clinic; its poster says to remove all needles first. Verified on medicine.um.edu.my. Not verified: its wish-list of data (pen counts, designs and materials, handling problems, recovery options).
- MyMediSAFE: new partners announced 25 Jul 2026; "eligible used insulin pens" at participating community pharmacies (CodeBlue, 29 Jul 2026). Not verified: which pens count as eligible, and its needle guidance.
- Malaysian rules on pharmacies taking loose sharps from the public: nothing explicit found.

## Safe things to say in the pitch

- "PenReturn is a counter-side data and safety tool that could support an existing pen-return programme, such as the one UMMC already runs. It is not affiliated with or endorsed by any of them."
- "It teaches the same first step the existing schemes we checked do: take the needle off at home."
- "Patients enter no name or IC number. The screen clears itself, with a spoken warning and an 'I need more time' button."
- "The manager sees an estimate of preventable medicine loss, with the clinician-related returns shown and left out, and every pen accounted for. It is an estimate, not savings, and the price is a placeholder."
- "All business rules, data and files are in Java with plain arrays; the screens only display. It works with no AI key and no internet."
- "Accessibility targets are built in (large type, 7:1 contrast, touch-first). They have not yet been tested with older users; that is our next step."
- Avoid: "compliant", "approved", "endorsed", "savings", "accessible to everyone", "in use at UMMC".
