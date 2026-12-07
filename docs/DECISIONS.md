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
| Look and mascot | A calm paper comic, kept simple: sky-blue paper; Kenya stands on it and asks each question in one speech bubble (the bubble holds the page heading); answers are flat paper cards with an ink line and a paper shadow; a taped note for the needle card and a stamped ticket number. A 4-step progress rail (Your pens, Needles, Check, Your number) sits above every step. The comic panel frame, the halftone and all tilt were removed to make the page calmer. The mic button moved into the header next to Sound. The ticket number is sized to the ticket's own width, so it cannot run off the edge. The mascot is Kenya, the PenReturn team's rhinoceros hornbill (from the Ystan35/repopo design mocks), redrawn here as flat SVG paper cutouts with five poses: idle, wave, point, think, cheer. How Kenya moves is in "Kenya's motion" below; nothing loops. Hidden from screen readers; no screen depends on it. Staff screens have their own stylesheet (only the tokens, font and die-cut header are shared): a header with the user and Log out, the menu down the side grouped by task (Overview, Returns, Containers, Reports, Administration), and a scrolling strip under the header on narrow screens. Flat: no mascot, no tilt, no paper shadows. | The brief asked for a comic, papercraft feel that still fits a calm counter for older users. |
| Kenya's line (typed text) | Only the question in Kenya's speech bubble types in, a letter at a time (a whole letter: a Tamil vowel sign or a Chinese character is never cut), and it takes at most 0.9 s. The answer buttons work from the first moment. Any tap or key finishes the line at once. There is no cursor. Hints, the needle card, notes, warnings, errors and the "see the pharmacist" screen never move. The real text stays in the heading the whole time and an `aria-hidden` copy on top does the showing, so the layout never shifts and a screen reader hears the text once. "Keep the words and Kenya still" turns it off, and so do the reduced-motion setting and `PATIENT_MOTION=off`. | The patient asked for the Paper Mario feel. Nothing safety-related depends on it, and it never delays a step. Whether it helps older users is a hypothesis: no study on typed text with older adults was found. |
| Sound (one control on every screen) | A "Sound" button in the header opens one dialog: Soft sounds, Read questions aloud, No sound, and Keep the words and Kenya still. Every reset goes back to the default, so one patient's choice never carries over to the next. The counter can change the default with `?sound=off`, `?sound=voice` or `?text=still` in the address. | One clear control instead of a cycling button, which older users could not predict. "No sound" stops the page's own audio without touching the system volume. |
| Default sound | Soft sounds are on by default, as the team wanted, but kept gentle: one blip per word (not per letter), low-to-mid notes (330-392 Hz), 70 ms each with a soft start, quiet, and only while the question types, so under a second per screen. No blips while the microphone is on, so the page cannot hear itself. The browser allows sound only after the first tap, so the very first screen is silent. | Age-related hearing loss affects high frequencies first, so blips are kept low. The real risk is not harm but annoyance over a long day at a shared counter, mostly for staff. The audio stays under 3 s per screen and can be switched off on every screen. If staff or volunteers find it tiring, the counter can start with `?sound=off`. |
| Read aloud | The whole text is on screen from the start and the voice reads the bubble, the needle card and any notes, at rate 0.9, then pauses 2 s and asks the question once more (a tap on an answer cuts it short). Kenya's voice is pitched a little higher (1.1) to suit a small bird; no more than that, because older ears lose high notes first. Voice choice: `?voice=<part of a name>` in the address if given; otherwise a voice on this computer (it works offline and sends nothing away), a "Natural" one first, then the computer's default. Edge's online Natural voices sound far less robotic but send the text to Microsoft and stop working offline, so they are used only when asked for (`?voice=natural`) or when the computer has no voice of its own for the language. Where the voice reports each word, that word is marked in yellow as it is said: local Windows voices do this, Google's online voices do not. Without those reports nothing is marked, and nothing is ever hidden while waiting for speech. It only speaks in a voice for the screen's language; if the computer has none (this test machine has no Malay or Tamil voice), the option is greyed out and a plain note says so. It never reads Malay in an English voice. The idle countdown stands still while it speaks, then allows 3 s. | A reveal tied to the voice would hide words a patient could already read, and it fails when speech is slow, blocked before the first tap or never starts. A highlight on full text simply does nothing when timing is missing. This replaces the earlier "no word highlighting" decision, because the highlight can no longer go wrong: it only shows words the voice says it is reading. |
| "No sound" and the idle warning | "No sound" also silences the spoken idle warning (the written one stays). Only replies to the microphone, which the patient switched on themselves, are still spoken. | Mute has to mean mute. |
| Kenya's motion | Three moves, each played once and each done before there is anything new to read. (1) **Turn**: going forward into a question screen, Kenya turns edge-on like a paper cutout (the old pose, smiling, for 0.16 s), then turns back in the new pose (0.16 s); the question types only after that, so it starts at about 0.3 s. (2) **Receipt**: on the success screen the ticket slides down once (0.45 s). (3) **Goodbye wave**: after Start over or the idle reset, Kenya pops up on the start screen and waves twice (about 1 s); the start line types after the wave. Any tap or key finishes every move and the typing at once, and a new screen cancels them, so Kenya can never be left half-turned. Back is instant. **Calm screens** (no move at all, the pose just changes): the first question (the needle-first card), the needle question, loose needles, the check-your-answers screen, "see the pharmacist" and the chatbot. Kenya never cheers on them. Only `transform` and `opacity` are animated, inside a box of fixed size, so nothing else on the page moves. **Off switches**: `PATIENT_MOTION=off` in `config.txt` (the hospital's switch; the default is on), the reduced-motion setting of the computer, `?text=still` in the address, and "Keep the words and Kenya still" in the Sound dialog for the patient. With any of them, Kenya still changes pose on every screen, so the character stays. No new art: the turn reuses the five SVG poses. | The patient asked for more Paper Mario feel. The evidence says older readers are more easily pulled away by things that compete with what they read, and that sudden motion grabs attention at any age, so every move ends before the reading starts and none plays next to a safety instruction. The edge-on turn is the one move that reads as paper (a flat thing showing how thin it is); squash and stretch read as rubber, so they were left out. A hospital switch fits the existing `config.txt` approach; the patient control reuses the existing Sound dialog instead of adding a new button. |
| Kenya's natural voice | Every fixed line of the patient screen (the `TXT` table in `app.js`, about 115 lines) is sent once, ahead of time, to ILMU text-to-speech (`ilmu-tts-v2.1`, voice `voice_4`, speed 0.9) by `java -cp bin penreturn.VoiceClips`, through `AIHelper.speak`. The MP3s are saved in `src/frontend/patient/voice/` with an index, and the patient screen plays them from this computer: offline, and nothing is sent when a patient uses it. English, Malay and Chinese only: ILMU lists no Tamil voice. A reading that includes any line with no clip (the ticket number, a chatbot reply, a mic reply) uses the computer's voice for the whole reading, so the voice never switches mid-sentence. With clips, the whole line being said is marked, not each word. `?voice=...` skips the clips. Each new clip is a line in `ai_log.txt`. | The Windows voices sound robotic and have no Malay or Tamil. ILMU's voices are built for Malaysian English, Malay and Mandarin. Making the clips ahead of time keeps the offline rule and sends no patient data; the text is the app's own. `AIHelper.speak` is the one AI call outside `ask(String)`, because the reply is audio, not text. |
| Icons | Line icons in SVG. The one emoji (the warning sign in the chatbot) was replaced. | The brief. |

## Assumptions (to replace with real answers)

- **Price.** RM18.50 per pen is a flat placeholder, not a hospital, MOH or supplier price. Partly used pens count at the full price.
- **Timings.** 90 s, 120 s and 30 s are guesses to test with older users.
- **Screen.** The px-to-mm figures assume a 21-24" 1080p screen at 100% zoom (about 3.6 px per mm). Measure on the real counter screen.
- **Speech.** The spoken warning only works when the browser has a voice for the language. Chinese and Tamil voices may be missing. Without one, the warning is on screen only.
- **Translations.** BM, Chinese and Tamil are machine drafts awaiting native review. `config.example.txt` turns on all four so judges and testers see them, with a comment that three are machine drafts; for real patients it should list only checked languages. The program's own default, with no setting, is still `en`.
- **Kenya's sounds and voice.** 0.9 s for typing, blip pitch and loudness, speech rate 0.9, voice pitch 1.1 and the 2 s pause before the question is asked again are guesses. Loudness also depends on the counter's speakers and system volume.
- **Voices on the counter computer.** This test machine (Windows 11, Chromium) has English and Chinese voices only. A Malay or Tamil voice has to be added in Windows settings, if one exists for that edition; we have not checked which ones Windows offers.
- **Motion timings.** 0.16 s per half-turn, 0.45 s for the receipt, about 1 s for the wave: guesses. The turn's look (edge-on at 84°, a sliver still showing) was judged only on this laptop.
- **Counter computer speed.** Tested on this laptop in Chromium, where everything ran smoothly. An old counter machine was not tested. If it stutters, set `PATIENT_MOTION=off`.
- **Kenya's voice.** `voice_4` (ILMU's brighter voice) and speed 0.9 were chosen without listening; listen to a few clips and rerun `VoiceClips` with another voice id if needed. ILMU's documentation lists Malay, English and Mandarin (and Indonesian, Cantonese); Tamil is not listed. Checked on docs.ilmu.ai, 7 Dec 2026.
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
- Do the typed questions feel friendly, or slow? Does anyone wait for the text before tapping?
- Are the soft blips audible, pleasant, annoying, or mistaken for an error beep? Ask the pharmacist too, after a full shift.
- Can they find the Sound button and turn sound off, or switch on reading aloud? Is the yellow word mark easy to follow?
- Kenya's turn between questions: do they notice it, like it, or find it distracting? Does anyone feel dizzy or uneasy? Does anyone wait for Kenya before tapping?
- Does the ticket sliding out make the end feel clear? Does the goodbye wave make the next patient look at the screen?
- Run it once with `PATIENT_MOTION=off` and once with it on, and ask which they preferred.
- On the real counter computer: does any move stutter? If so, turn motion off there.
- Does hearing the question a second time help, or feel slow? Is 2 s the right pause? Does the higher voice sound friendly or silly, and is it still clear?
- If the counter runs Edge, compare a local voice with `?voice=natural` (online) and ask which they understand better.
- Is rate 0.9 the right speed? How do "IC" and "EXP" sound in each voice?

## Cut, or left for the roadmap

- **Pen design and material capture.** It would need a change to the record file format, a patient question with product pictures (trademark and art issues) and new tests. It is also not verified that the programme asked for it (we could not find it in its public material). Roadmap.
- **"Your number was shown to the pharmacist" after a reset.** Cut: showing it on the start screen would tell the next person that the previous one returned pens.
- **A visible countdown number** on the warning. Cut: the spoken and written warning is simpler.
- **Swing window redesign.** Not touched; the hackathon requires the HTML/CSS/JS screens. The instruction sheets it shares did change.
- **A talk gesture while the question types.** Cut: it would move right next to the words being read. The typing is Kenya talking.
- **An idle rock or loop on the start and thank-you screens.** Cut: the goodbye wave is a single play and covers the same job. The thank-you (ticket) screen has the receipt slide instead, so the number is still when it has to be read.
- **A "pleased" pose that waits after each answer.** Folded into the turn: the old pose smiles as it turns away, so the next question is never held back.
- **Confetti, particles, parallax, hover wiggles, spinning, squash and stretch, travel across the screen.** Cut: decoration, or they move while the patient reads.
- **New pose art (side or back views for the turn).** Not needed: the edge-on turn works with the existing front-facing poses.
- **Text revealed in step with the voice.** Replaced by full text with a word mark (see Read aloud).
- **A timed guess of the spoken word when the voice gives no timing.** Cut: it drifts and would mark the wrong word.
- **Blips on every letter.** Cut: too busy. One per word.
- **Kenya's original raster art.** Not shipped: it is marked reference only in the source repo, so the poses were redrawn as SVG.

## Sources checked (6 Dec 2026)

- Sanofi Singapore, SoloStar Reborn: remove the needle into a sharps bin and return the empty pen at listed hospital or polyclinic pharmacies. Verified on campus.sanofi (sg/patient-support/resources-and-tools/solostar-reborn).
- UK PenCycle (Novo Nordisk pens): remove the needle and dispose of it separately before packing pens. Verified only through retailer pages (Chemist-4-U, Boots), not Novo Nordisk's own site.
- UMMC/PPUM Diabetic Pen Return Program: exists, run with Pharmacy, the Diabetic Care Unit and the Paediatric Clinic; its poster says to remove all needles first. Verified on medicine.um.edu.my. Not verified: its wish-list of data (pen counts, designs and materials, handling problems, recovery options).
- MyMediSAFE: new partners announced 25 Jul 2026; "eligible used insulin pens" at participating community pharmacies (CodeBlue, 29 Jul 2026). Not verified: which pens count as eligible, and its needle guidance.
- Malaysian rules on pharmacies taking loose sharps from the public: nothing explicit found.
- Chrome refuses `speechSynthesis.speak()` until the page has had a tap ("not-allowed"), since Chrome 71: Chromium blink-dev intent thread and the matching web-platform test. Verified.
- Word timing (`boundary` events): reported missing for Google's online voices and present for local voices (W3C speech-api list, PhET issue). Verified on our test machine: Microsoft David marked words as it spoke.
- Age-related hearing loss starts in the high frequencies and makes speech in noise hardest (NCBI StatPearls, NIH). No source gave an exact cut-off.
- WCAG 2.x 1.4.2 (audio over 3 s needs a stop or its own volume) and 2.2.2 (movement over 5 s needs pause, stop or hide): from the standard's text. Ours: audio under about 1 s per screen unless reading aloud was chosen, typing under 1 s, and both can be turned off on every screen.
- Not verified: which Malay and Tamil voices Windows offers, and any study of typed text with older adults.
- Connelly, Hasher & Zacks (1991), Psychology and Aging: older adults read more slowly when distracting text sits inside the passage. Later work (e.g. Kemper & McDowd) argues over the reason, not over whether reading gets slower. Applies to text next to text; motion was not studied.
- Christ, Castel & Abrams (2008): a new moving object captured attention about as much in older as in younger adults. Other onset studies found older adults take longer to recover from a sudden onset. Most use flashes or new objects, not a character turning, so this is indirect.
- WCAG 2.3.3 Animation from Interactions (AAA, not required): motion started by an interaction should be possible to turn off, unless essential; it names vestibular problems. WCAG 2.2.2 (A): automatic motion over 5 s needs pause, stop or hide. Ours: each move is under about 1 s and the off switches above exist. Verified on w3.org.
- Agrawal et al. (2009), Archives of Internal Medicine, NHANES: balance problems (a vestibular proxy) rise steeply with age, to most adults over 80. It measures balance, not motion sickness from screens, so it only says a counter for older users should keep motion small.
- Paper Mario: Nintendo's own Iwata Asks interviews and translated developer interviews (Shmuplations) describe the picture-book, paper-cutout look and Super Paper Mario's flip between 2D and 3D. No official source describes the edge-on turn; that is our reading of the games, not a sourced claim.

## Safe things to say in the pitch

- "PenReturn is a counter-side data and safety tool that could support an existing pen-return programme, such as the one UMMC already runs. It is not affiliated with or endorsed by any of them."
- "It teaches the same first step the existing schemes we checked do: take the needle off at home."
- "Patients enter no name or IC number. The screen clears itself, with a spoken warning and an 'I need more time' button."
- "The manager sees an estimate of preventable medicine loss, with the clinician-related returns shown and left out, and every pen accounted for. It is an estimate, not savings, and the price is a placeholder."
- "All business rules, data and files are in Java with plain arrays; the screens only display. It works with no AI key and no internet."
- "Accessibility targets are built in (large type, 7:1 contrast, touch-first). They have not yet been tested with older users; that is our next step."
- "Kenya types each question in under a second. A tap shows it at once, and the answer buttons never wait."
- "Sound has one control on every screen: soft sounds, reading aloud, or none. It never reads Malay or Tamil in an English voice; if the computer has no voice for a language, it says so."
- "Safety instructions, like taking the needle off, never move, and Kenya stands still on those screens."
- "Kenya turns like a paper cutout between questions, then holds still while you read. A tap skips it, and the hospital can switch all motion off in one line of the config file."
- Avoid also: "proven to help older users", "vestibular-safe", "Paper Mario style" (say "papercraft" instead; it is not affiliated with Nintendo).
- Avoid: "compliant", "approved", "endorsed", "savings", "accessible to everyone", "in use at UMMC".
