# Quick Help verification

Fresh implementation in QuickHelp-New. The pre-existing GitHub checkout and desktop starter were not used as the implementation base. No existing database was migrated.

## Phase record

| Phase | Files and implementation | Observed checks |
| --- | --- | --- |
| 1–2 | pom.xml, application.properties, schema.sql, Data.java. Java 21 compile target and dedicated MySQL 8.0.46 schema. | MySQL rejected a column-level constraint referencing multiple columns. Changed to a table-level constraint and verified startup. A completed ₹120 booking, payment and rating survived a server restart. |
| 3–5 | QuickHelp.java, Accounts.java. BCrypt, session invalidation, role checks, assistant application and protected profile image. | MockMvc covered registration, invalid credentials, duplicates, blocked users, password changes, profile editing, role denial, missing write header, photo upload/retrieval and assistant rejection. |
| 6–9 | Bookings.java, Catalog.java. Offers, conflict detection, service rates, payment references, reviews and notices. | Integration tests checked overlap, rejection, early start denial, invalid steps, booking ownership, cancellation, ₹120 calculation, completion, review eligibility and duplicates. Catalogue creation and deactivation passed. |
| 10–12 | static/index.html, style.css, guide.svg, icons, app.js, lang.js. Three roles, guided booking, Easy Mode, language selection, browser speech controls and contact. | Chrome checked Telugu and Hindi home prompts, English return, Easy Mode persistence and role workflows. Public home, listing, service details, join, login, help, contact and registration had no horizontal overflow at 320, 390, 768 and 1440 pixels. Desktop and mobile homepage images inspected. |
| 13 | FlowTest.java and qa/browser.py. | Maven clean test and package passed. Six JUnit tests, zero failures, errors or skips. Browser run against MySQL passed all six grouped checks with no captured page errors, console errors, HTTP errors or failed requests. |
| 14–16 | README.md, .env.example, Start-Local.ps1, Dockerfile, .dockerignore and render.yaml. | Packaged Java app launched on loopback port 8198. Local launcher and catalogue verified. Docker and remote deployment unverified. |

## Reproduce

Use Java 21 or later. This PC used JDK 22 compiling for Java 21. Stop any process holding the target JAR before a Windows clean build. Maven uses the isolated H2 test profile configured in FlowTest. From the project root run:

```powershell
mvn clean test
mvn package
```

For the Chrome exercise, use a separate local instance on port 8199, the same admin environment variables for test and server, and a fresh disposable MySQL schema. Install Chrome and Python. The test creates accounts and a scheduled booking, changes availability and submits a service edit. Keep synthetic records out of public environments.

```powershell
python -m pip install playwright
$env:QA_URL='http://127.0.0.1:8199'
python qa/browser.py
```

The recorded local run used a fresh dedicated database before handover. Synthetic records were removed after testing. The timing check uses a booking 12 minutes ahead, inside the 15-minute early start window.

## What the browser verified

- Public page load, language selection and Easy Mode after reload.
- Separate assistant and admin sessions, application submission, approval and availability.
- Citizen registration at 390 pixels, six booking steps, estimate and confirmation.
- Assistant acceptance, start and completion, then a citizen review.
- Admin payment tracking, statistics screen and catalogue edit submission.
- Private support request, reply, notification read action and logout.

## Limits

No physical phone, microphone, screen reader, actual payment, hosted Render environment or managed production database was verified. No external messages were sent. Speech and language support depend on the browser. Some admin text, service content and server messages fall back to English. Expiry scheduling, simultaneous multi-process races, all screen-reader interactions, the interactive local password prompt and every individual button were not exhaustively tested. Notifications are in-app only. Approvals rely on manual operator review. Use synthetic data until deployment and privacy reviews are complete.

## Additional verification

The updated Maven suite contains nine tests, including expired booking closure, rejected and cancelled payment state, disabled notification channels and the payment verification predicate. Tests of the predicate use local test values and do not claim provider connectivity. The MySQL migration was first applied to the isolated QA schema containing an older cancelled booking.

The extended Chrome suite runs on port 8199 and checks the original workflow plus profile edits, password changes, cancellation, history, user search areas, the activity log and refund tracking. Run python qa/mobile.py for the Hindi and Telugu Pixel 7 emulation checks, including denied microphone permission, manual fallback and zero due after cancellation. The voice read-aloud test observed browser speech synthesis start and stop, without evaluating audio quality. External providers, live speech transcription, physical hardware and hosted deployment are still unverified.
