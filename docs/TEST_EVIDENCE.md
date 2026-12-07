# Live AI test evidence

Each AI feature was called once or more against the real ILMU service on **7 Dec 2026**, through the running
web server (`run.bat --web`) on the demo data. Every input below is made up, and so is the demo data. The replies are copied
from `data/ai_log.txt`, which logs every AI call. "Accepted" means Java's checks passed and the reply was shown;
"refused" means Java hid it and the page used its fallback.

- Text model: `ilmu-glm-5.3` at `https://api.ilmu.ai/v1/chat/completions`
- Voice model: `ilmu-tts-v2.1` at `https://api.ilmu.ai/v1/audio/speech`, voice `voice_4`
- The key was in a local `config.txt`, which is not in the repository or the submission.

These were single tries, not a measured accuracy rate. They show that the features run against the real model and
that Java's checks act on its real replies. They do not show the answers are clinically right: a pharmacist has not
reviewed them.

## Results

| Feature | Who | Fictional input | Reply (shortened where marked) | Java |
|---|---|---|---|---|
| Patient chatbot, English | Patient | "How should I keep my used pens until I bring them back?" | "Secure the outer protective cap firmly onto the de-needled pen casing. Place de-needled pen bodies inside a clean, dry plastic bag." | Accepted. The AI chose lines from the fixed instruction sheet; it did not write new advice. |
| Patient chatbot, Bahasa Melayu | Patient | "Macam mana saya simpan pen terpakai sebelum bawa ke farmasi?" | "Pasangkan penutup keselamatan luar pada badan pen dengan kemas. Masukkan badan pen yang bebas jarum ke dalam beg plastik bersih dan kering." | Accepted, as above. |
| Loose speech match, English | Patient | Screen "state", said: "there is still a bit of insulin left inside it" | `PARTIAL` | Accepted as a listed option. The page only highlights "Partly used"; the patient still taps. |
| Loose speech match, Bahasa Melayu | Patient | Screen "mode", said: "saya bawa pen sendiri hari ini, bukan untuk orang lain" | `pens` | Accepted as a listed option, highlighted only. |
| Counselling questions | Pharmacist S101 | Visit V-001 (demo): 4 pens, all empty, reason side effects | 1. What side effects did you experience after using this injectable pen? 2. Have you discussed these side effects with your prescriber or doctor? 3. Did the side effects happen shortly after each injection or at other times? | Accepted: 3 numbered questions, no advice on medicines. |
| Monthly report summary | Manager M201 | November 2026 report (demo) | "In 2026-11, branch B101 logged 10 return records covering 30 pens and 43 loose needles, of which 12 pens were judged preventable and 6 pens were expired unused. The valued preventable and review pens totalled RM 129.50, ... To reduce preventable waste, the branch could tighten stock rotation and dispense fewer pens per refill so fewer expire before use." | Accepted. Every number is in the report. |
| Program health summary | Administrator A301 | December 2026 figures (demo) | First two tries: 86 and 82 words. Third try: cut off mid-sentence ("... and the returns"). | Refused twice for length. **The cut-off reply was accepted**, which was a bug; fixed below. |
| Program health summary, after the fixes | Administrator A301 | Same | "The program logged 3 records and 5 returned pens this month, with 0 incidents and 0 voided records. ... the administrator should check the failed AI replies and clear the pending visits before day end." | With the 60-word prompt at 600 tokens: 1 accepted, 1 cut off and refused. At 1200 tokens: 3 of 3 accepted. |
| Kenya's voice clips | Built ahead of time by `VoiceClips` | The 334 fixed lines of the patient screen in English, Malay and Chinese (6,818 characters) | 334 MP3 files | All 334 passed the MP3 check and are logged as `VOICE-en`, `VOICE-bm` and `VOICE-zh` lines. The patient screen plays them with no internet. |

## What the live calls found, and what changed

1. **A reply cut off at the token limit was accepted.** The model stopped mid-sentence and every other check
   passed. `AIHelper.extractTextFromJson` now refuses any reply the server marks `finish_reason: "length"`, for
   every feature. A test was added.
2. **Replies ran over the word limit.** The prompt asked for at most 80 words and the model wrote 82 and 86. The
   prompt now asks for 60, while Java still accepts up to 80.
3. **600 tokens was too few.** Two of four health summaries were cut off. `max_tokens` is now 1200; Java's checks still
   limit what is shown. After the change, 3 of 3 health summaries finished, each in 2 to 3 seconds.
4. **A correct but confusing figure.** The monthly summary says "12 pens were judged preventable" and also "RM 92.50 for 5
   preventable pens". Both are true: 12 pens are in the PREVENTABLE category, and 5 of them are priced after the
   clinician-related pens are taken out. A reader could still misread it. The summary check confirms each number
   exists in the report, not that it is attached to the right label (this is already listed under Known limits in the README).
5. **The rate guard works.** A second speech match sent within 3 seconds of the first was not sent to the AI, as designed.

## Not tested live

- Speech from a real microphone. The transcripts above were typed into the API, not spoken.
- Chinese and Tamil chat. The chatbot and speech matching cover English and Bahasa Melayu only.
- Whether the Malay and Chinese clips sound right to fluent speakers. Nobody has listened to all 334.
- Clinical review of the chatbot lines and counselling questions by a pharmacist.
- Behaviour under load, or when ILMU is slow. With no key or no internet, every feature falls back; the test suite covers that with a fake server.
