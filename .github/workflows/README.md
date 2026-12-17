# Workflows

GitHub Actions files (`.yml`) go here. Our scheduled "robot" that checks the weather, sends rain warnings and leave-now alerts, and deletes old photos lives here.

- Owners: Ker Li (alerts / rain-warning / test-push), Isaac (FR3.3 photo-cleanup)
- Keys and tokens go in GitHub's hidden **Settings → Secrets and variables → Actions** settings, never in a file.

## Shared secret

All Firebase workflows use the same repository secret:

- `FIREBASE_SERVICE_ACCOUNT` — full JSON contents of the Firebase Admin SDK service-account key (never printed in logs, never committed to Git).

## Workflows

| File | Purpose | Trigger | Script & tests |
| :--- | :--- | :--- | :--- |
| `rain-warning.yml` | FR4.1 campus heavy-rain forecast check (`> 15 mm/h`) and FCM warnings to `rain_z1..rain_z10` | Every 15 minutes (`*/15 * * * *`) + manual `workflow_dispatch` (`dry_run` default `true`) | `robot/rain-warning.js`, `robot/rain-logic.js`, `robot/rain-logic.test.js` (details in `docs/RAIN_WARNING.md`) |
| `photo-cleanup.yml` | FR3.3 14-day photo cleanup and anonymous `stats/{reportId}` preservation | Daily at `19:00 UTC` (`03:00 MYT`, `0 19 * * *`) + manual `workflow_dispatch` (`dry_run` default `true`) | `robot/photo-cleanup.js`, `robot/photo-cleanup-logic.js`, `robot/photo-cleanup-logic.test.js` |
| `test-push.yml` | Manual single-message FCM smoke test | Manual `workflow_dispatch` only | `robot/send-test-push.js` |

---

## `photo-cleanup.yml` (FR3.3) — Setup & Usage

### What it does
Matches the manual **"Clean now"** button in `app/src/main/java/my/edu/um/rainready/data/StaffAdminRepository.kt`:

1. Queries Firestore `reports` with `createdAt <= now - 14 days`.
2. Filters each report with the FR3.3 14-day rule:
   - If the report has `fixedAt`, photos become eligible 14 days after `fixedAt`.
   - If the report was never fixed (`fixedAt` is `null` or `""`), photos become eligible 14 days after `createdAt`.
3. Skips any eligible report whose `reports/{reportId}/photos` subcollection is already empty (idempotent — existing `stats/{reportId}` records are not overwritten).
4. Atomically deletes all documents in `reports/{reportId}/photos/*` and writes an anonymous summary to `stats/{reportId}` (`statId`, `zoneId`, `category`, `date` in `Asia/Kuala_Lumpur`, `wasConfirmed`, `timeToFixMinutes`, `cleanedAt`). Parent `reports/{reportId}` documents are preserved and no PII (`createdBy`, `reporterEmail`, `note`, `lat`, `lng`) is copied.

Photos are stored in Firestore (`reports/{reportId}/photos/{photoId}`), not Cloud Storage, per `docs/DATA_LAYOUT.md` Decision 4.

### Running safely on GitHub Actions
1. Confirm `FIREBASE_SERVICE_ACCOUNT` is set under **Settings → Secrets and variables → Actions** (already configured for `rain-warning.yml`).
2. Open the **Actions** tab → **photo-cleanup** → **Run workflow**.
3. Leave **`dry_run` checked (`true`, the default)** for the first run. Inspect the logs to verify which reports and photo IDs would be deleted and what `stats/{reportId}` values would be written (zero Firestore deletes or writes occur in dry-run mode).
4. Once verified, uncheck **`dry_run` (`false`)** to run live deletion manually, or let the daily `0 19 * * *` schedule on `main` handle cleanup automatically.

### Concurrency & failure reporting
- `concurrency` group `photo-cleanup` (`cancel-in-progress: false`) ensures scheduled and manual runs never overlap.
- Unit tests (`node --test robot/photo-cleanup-logic.test.js`) run before `firebase-admin@14.5.1` is installed or executed.
- Query failures or per-report cleanup failures exit with code `1` (red run) so issues are visible in GitHub Actions.

### Running locally
- **Unit tests (no Firebase or npm install required):**
  ```bash
  node --test robot/photo-cleanup-logic.test.js
  ```
- **Local Firestore emulator smoke test (optional):**
  Start the local emulator (`firebase emulators:start --only firestore --project rainready-app`), install `firebase-admin@14.5.1` (`npm install --no-save firebase-admin@14.5.1`), then run:
  ```bash
  # Dry run first
  FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 DRY_RUN=true node robot/photo-cleanup.js
  # Live against local emulator
  FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 DRY_RUN=false node robot/photo-cleanup.js
  ```

