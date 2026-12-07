# PenReturn Setup Guide

## Quick test (copy and paste, no programming needed)

For Windows 10 or 11 with Chrome or Edge.

**Step 1. Install Java (first time only).** Press the Windows key, type `powershell`, press Enter, paste this line and press Enter. Say yes to any questions, then close the window.

```powershell
winget install --id EclipseAdoptium.Temurin.21.JDK -e
```

**Step 2. Get the program.** On the project's GitHub page choose **Code > Download ZIP** (you need to be signed in with an account that has access). Right-click the downloaded file and choose **Extract All**.

**Step 3. Open PowerShell in the program folder.** Open the extracted folder until you can see the file `run.bat`. Click the address bar at the top of the window, type `powershell` and press Enter.

**Step 4. Start it.** Paste this line and press Enter:

```powershell
if (!(Test-Path config.txt)) { Copy-Item config.example.txt config.txt }; .\build.bat; .\run.bat --web
```

One warning during the build is normal. Wait for the line `PenReturn web server running`.

**Step 5. Try it in the browser.**

- Patient screen: <http://localhost:8080/>
- Staff screen: <http://localhost:8080/staff/> (pharmacist `S101` PIN `1234`, manager `M201` PIN `5678`, administrator `A301` PIN `9999`)

**To stop:** click the PowerShell window and press Ctrl+C (answer `Y` if asked), or close the window.

**To start again:** repeat steps 3 and 4. **To start over with the original sample data:** delete the folder and extract the ZIP again.

Without an API key the AI features show their plain fallback; everything else works. If something goes wrong, see [Troubleshooting](#8-troubleshooting) or send a photo of the PowerShell window to the team.

## 1. Prerequisites

- Windows, with Command Prompt or PowerShell for the `.bat` scripts.
- Java Development Kit 11 or newer on your `PATH` (check with `javac -version`). The code compiles with `--release 11`; it has been run and tested on JDK 27 only.
- Chrome or Edge for the web screens.
- An API key only for the AI features. Everything else works without a key or internet.

Run every command from the project folder.

## 2. Configuration (`config.txt`)

```powershell
copy config.example.txt config.txt
```

Put your key in `API_KEY`, or leave it empty to run without AI. `config.txt` holds the key and is never committed.

| Key | Meaning |
|---|---|
| `API_KEY`, `API_URL`, `MODEL` | AI service |
| `BRANCH_ID` | This branch, used in record IDs |
| `COST_PER_PEN` | Price used for cost estimates |
| `PENBODY_STREAM` | Recycling stream name for pen bodies |
| `FRONTEND` | `WEB` (default) or `CONSOLE` |
| `UI_MODE`, `USE_COLOR` | Console drawing only (`UNICODE` or `ASCII`) |
| `PWA_ENABLED`, `PWA_PORT` | `PWA_ENABLED=false` stops the Swing window starting the web server; `PWA_PORT` is the web port |
| `PUBLIC_HOST` | Empty on the counter computer: the server answers this computer only. A public demo sets its domain (no `https://`); the server then listens on every interface and accepts only that domain |
| `SHARPS_CAPACITY`, `PENBODY_CAPACITY` | Container sizes (`PENBODY_CAPACITY` at least 100) |
| `CHECKED_LANGUAGES` | Patient languages offered: any of `en,bm,zh,ta`. The example file lists all four for the demo; bm, zh and ta are unchecked machine drafts. Without the line, only `en`. |

## 3. Compile

```powershell
.\build.bat
```

or `javac -encoding UTF-8 -d bin src\backend\penreturn\*.java`. One warning about `ExtendedOpenOption` is expected.

The other scripts compile only when `bin` has no classes yet, so run `build.bat` again after pulling changes.

## 4. Run

Start one of these:

| Command | What starts |
|---|---|
| `.\run.bat` | What `FRONTEND` in `config.txt` says. `--web`, `--console` or `--gui` override it. |
| `.\run_patient_app.bat` | The web server only |
| `.\run_gui.bat` | The Swing staff window, with the web server unless `PWA_ENABLED=false` |

Web screens:

- Patient: `http://localhost:8080/`
- Staff: `http://localhost:8080/staff/`

The server listens on `127.0.0.1` only, so the pages open on this computer and not from phones or other devices. In a terminal, press Ctrl+C to stop.

## 5. Demo accounts

| Staff ID | Name (fictional) | Role | PIN |
|---|---|---|---|
| S101 | Dr. Alice Tan | Pharmacist | 1234 |
| M201 | Marcus Wong | Manager | 5678 |
| A301 | Elena Rodriguez | Administrator | 9999 |

The PINs are stored in plain text in `data/users.txt`; replace them before any real use. Three wrong PINs lock an account for 60 seconds. Staff sessions end after 5 minutes without activity.

## 6. A short walkthrough

1. On the patient screen choose "Return pens", answer the questions and submit. Note the visit number.
2. Log in as the pharmacist, open the visit, tick the safety checks and complete it.
3. Log in as the manager and open the monthly report for 2026-10 or 2026-11.
4. Consolidate 2026-11 with `export_B102_2026-11.txt`.
5. Log in as the administrator to see the AI log and file integrity.

Using the app changes the files in `data/`. To get the sample data back:

```powershell
git checkout -- data
```

This discards everything recorded since the last commit.

## 7. Tests

```powershell
.\test.bat
```

or `java -cp bin penreturn.SystemVerificationTest`. The tests work in temporary folders; one scenario also reads the sample data in `data/`.

To try 4 counselling prompts against the API in `config.txt`: `java -cp bin penreturn.PromptTest`.

## 8. Troubleshooting

| Problem | What to do |
|---|---|
| `javac` is not recognised | Install a JDK and add its `bin` folder to `PATH`. |
| Port 8080 is busy | Change `PWA_PORT` in `config.txt`. |
| The program says another copy is running | Close it. Only one copy may use the data folder. After a crash the program asks before clearing `data\app.lock`. |
| Only English is offered to patients | Add languages to `CHECKED_LANGUAGES` once a fluent speaker has checked them. |
| AI features show their fallback | Check `API_KEY`, `API_URL` and the internet connection. The AI log (administrator) records failures. |
| Voice input does nothing | It works in English and Bahasa Melayu, and needs a microphone, permission in the browser and internet. |

## Public demo on Railway

For judges to try in a browser. The pharmacy itself does not need this. The `Dockerfile` and `deploy.sh` build the app and write their own `config.txt`: made-up demo data, **no AI key** (a public page must not spend your credit; every AI feature falls back), the port Railway gives and `PUBLIC_HOST` from Railway's domain.

1. Push the branch to GitHub. In Railway: New Project, Deploy from GitHub repo, pick this repo and branch. Railway finds the `Dockerfile`.
2. Service Settings, Networking: Generate Domain. Redeploy once so `RAILWAY_PUBLIC_DOMAIN` is set.
3. Optional: add a Volume mounted at `/app/data` so returns survive a redeploy. Without it, the sample data comes back on every deploy.

Anyone with the link can use the staff demo buttons and add records. Never put real data or a real key on a public host.
