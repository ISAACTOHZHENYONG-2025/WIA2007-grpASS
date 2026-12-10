# Robot scripts

The scripts the scheduled GitHub jobs run (Node.js): read Open-Meteo, read Firestore, send push alerts, and delete photos after 14 days.

- Owners: Ker Li (rain warning & alerts), Isaac (FR3.3 photo cleanup)
- The schedules themselves are in `.github/workflows/` (see `.github/workflows/README.md`).
- Never commit service account keys. Use GitHub Secrets (`FIREBASE_SERVICE_ACCOUNT`).

## Scripts & unit tests

- **Rain warning (FR4.1):** `rain-warning.js`, `rain-logic.js`, `rain-logic.test.js` (`node --test robot/rain-logic.test.js`)
- **14-day photo cleanup (FR3.3):** `photo-cleanup.js`, `photo-cleanup-logic.js`, `photo-cleanup-logic.test.js` (`node --test robot/photo-cleanup-logic.test.js`)
- **Manual test push:** `send-test-push.js`
