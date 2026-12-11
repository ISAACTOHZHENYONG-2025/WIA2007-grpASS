# NFR1 50-phone speed test

Owner: Ker Li. Analysis: Jingying. Card: "Write 50-phone NFR1 speed test script".

**NFR1:** with 50 phones using the app, a confirmed report turns the zone red on other phones within 5 s, and the map is ready within 5 s.

## What it does
- Opens **50 simulated phones** (separate Firebase app instances), each listening to `zones` and the last 6 h of `reports`, like the map screen.
- Each **round**: creates a `LOADTEST_<runId>_<nn>` report (setup, not measured), then 2 test accounts confirm it through **the same transaction as `ReportRepository.confirmReport`** (count 2, then 3 = confirmed = zone red). Then the report is marked fixed so the zone does not stay red.
- For every confirmation and every phone it logs when the change arrived. Only server events are counted (`fromCache == false`, `hasPendingWrites == false`). Writers and listeners are separate instances in one process, so all times use one clock.
- Logs each phone's **time to first snapshot** too.
- At the end it deletes all of this run's `LOADTEST_` reports. The rain robot's leave-now step ignores `LOADTEST_` reports.

## Timing of one round (default `--gap-sec 12`)
| Time in round | Step | Measured? |
|---|---|---|
| 0 s | Create `LOADTEST_<runId>_<nn>` (unconfirmed, count 1) | no (setup) |
| 2 s | Test account 1 confirms (count 2) | **yes** (`#c2`) |
| 4 s | Test account 2 confirms (count 3, confirmed = zone red) | **yes** (`#c3`) |
| up to 12 s | Wait, so every listener can receive both changes | |
| 12 s | Mark the report fixed (zone no longer red) | no |

After the last round the script waits **5 s more** for late deliveries, then deletes the run's reports. Anything that has not arrived by then counts as **missed**. Before round 1 it waits 8 s so all listeners have their first snapshot.

**Cleanup** deletes each `LOADTEST_` report, **all** of its subcollections (`confirmations`, and `flags` / `photos` if any exist) and its `reports_private` row.

## Output (in `results/`, upload to Drive > Testing, not to GitHub)
| File | Columns |
|---|---|
| `nfr1_<runId>_events.csv` | runId, eventId, listenerId, t0Ms, receiveMs, latencyMs, docPath, fromCache, commitMs |
| `nfr1_<runId>_first_snapshot.csv` | runId, listenerId, subscribeMs, firstSnapshotMs, ttfsMs |

- `t0Ms` = just before the confirm transaction starts (the "tap"). `latencyMs = receiveMs - t0Ms`. `commitMs` (extra) = when the transaction finished.
- `eventId` = `<reportId>#c2` (2nd confirmation) or `#c3` (3rd, the one that turns the zone red).
- A missed delivery is a row with `receiveMs` empty.
- The console prints average / median / p95 / worst / missed / % under 5 s. Jingying writes the analysis.

## Run
```
cd tools/nfr1-load-test
npm install
```
**1. Emulator dry run first** (no real data touched). In another terminal at the repo root:
```
firebase emulators:start --only firestore,auth --project rainready-app
```
Then:
```
node nfr1-load-test.js --mode emulator
```
It creates two verified test users in the Auth emulator itself.

**2. Real project, once** (agree the time with the team):
1. Check in the Firebase console that the **real security rules are deployed** (the test-mode rule expired 6 Dec).
2. Set (do not commit any of these):
   - `FIREBASE_WEB_CONFIG`: the web app config JSON from the Firebase console
   - `LOADTEST_ACCOUNTS`: `email:password,email:password` (2 or more verified UM test accounts)
   - `FIREBASE_SERVICE_ACCOUNT` (JSON) or `GOOGLE_APPLICATION_CREDENTIALS` (path): admin access, only for creating, fixing and deleting the `LOADTEST_` reports
3. Run:
   ```
   node nfr1-load-test.js --mode real --i-checked-rules
   ```
4. If it stops early: `node nfr1-load-test.js --mode real --cleanup-only all`

Options: `--listeners 50` `--rounds 10` `--gap-sec 12` (about 2 minutes) `--zone Z1` `--out results`.

## Notes
- `node_modules/` and `results/` are ignored by `tools/nfr1-load-test/.gitignore`, so generated files are never committed.
- During the real run, anyone with the app open sees a test pin in the chosen zone for a few seconds per round.
- The 50 phones run on one computer and one network, so this tests Firestore under 50 listeners, not 50 different phone networks.
- `node --test stats.test.js` checks the summary maths.
