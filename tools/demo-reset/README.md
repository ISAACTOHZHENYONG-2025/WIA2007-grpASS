# RainReady Demo-Data Reset Script

Resets Firestore (`zones`, `reports` + `photos`/`confirmations`/`flags`, `reports_private`, `notices`, `zoneWarningCooldowns`, `zoneRedAlerts`, `stats`) and optionally seeds the clearly labelled scripted storm scenario or resets allowlisted disposable demo test accounts between video recording takes.

## Commands

Run from the repository root (requires `firebase-admin@14.5.1` when targeting Firestore):

```bash
# 1. Dry-run preview (zero writes)
node tools/demo-reset/demo-reset.js --dry-run --seed-storm

# 2. Local Firestore emulator — reset to clean green campus
FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node tools/demo-reset/demo-reset.js

# 3. Local Firestore emulator — reset and seed labelled demo storm
FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node tools/demo-reset/demo-reset.js --seed-storm

# 4. Live Firebase project (requires explicit --confirm-live + service account)
GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json \
  node tools/demo-reset/demo-reset.js --confirm-live

# 5. Live Firebase project + reseed labelled storm + reset allowlisted demo-* accounts
GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json \
  node tools/demo-reset/demo-reset.js --confirm-live --seed-storm --reset-test-accounts
```

## Safety Guards

- **No accidental live wipes:** When `FIRESTORE_EMULATOR_HOST` is not set, the script refuses to write unless `--confirm-live` is passed explicitly.
- **Account allowlist:** `--reset-test-accounts` only deletes the 4 disposable demo accounts (`demo-student@siswa.um.edu.my`, `demo-student2@siswa.um.edu.my`, `demo-student3@siswa.um.edu.my`, `demo-staff@um.edu.my`) and never touches real student or team accounts.
- **No real leave-now pushes:** the seeded storm reports use IDs starting `DEMO_STORM_`, which the leave-now robot ignores (`robot/leave-now-logic.js`, `isIgnoredReportId`), so a live `--seed-storm` never sends "Leave now" alerts. To demo FR4.3, use the workflow's test mode (`test_topic` + `simulate_red_zone`).
- **Phone-side reset:** After running this script, tap **Settings → Rain warning backup (Debug) → Clear local dedupe** on each recording phone. Each `--seed-storm` run also generates a fresh `DEMO_STORM_NOTICE_<unixSeconds>` ID so the FR4.2 staff-notice pop-up re-appears cleanly on retakes.

## Unit Tests

```bash
node --test tools/demo-reset/demo-reset-logic.test.js
```
