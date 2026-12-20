# Route-check test data (FR2.3)

Reusable test data for the four route-check verdicts, using the agreed campus data in
`app/src/main/assets` (buildings.json, paths.geojson, zones.geojson). It builds on the Week 1
test cases RC-01 to RC-04. Owner: Ker Li.

| ID | Trip | Data loaded | Expected |
|---|---|---|---|
| RC-01 | KK8 → FSKTM | nothing | **Go.** P01 |
| RC-02 | LRT → MAINLIB | staff override `yellow` on Z6 (2 h) | **Go, take care.** P14, no leave-early line (a staff caution, not rain) |
| RC-03 | KK3 → FASS | confirmed fallen tree in Z5 (40 min ago) | **Use safer route** P04, +4 min, P03 grey |
| RC-04 | KK3 → FASS | confirmed flood in Z2 (25 min ago) | **No safe route reported**, P03 and P04 grey |
| EX-01 to EX-05 | KK3 → FASS | optional edge cases: grey report, fixed report, report older than 6 h, staff red, expired override | see `scenarios.json` |

Same trips as Jingying's `RouteVerdictEngineTest`, except RC-04 uses KK3 → FASS so that **both** of its paths are blocked (her test uses KK12 → FSCI, which has one path).

## Why the data is like this
- Zone colours come from Jingying's rules: confirmed, unfixed report under 6 h = red; staff override = its colour; rain forecast on low/medium ground = yellow.
- **Rain can't be seeded**: the app reads the live Open-Meteo forecast. So RC-02 gets yellow from a staff override. Check the Home weather line before testing: the four main cases still give the same verdict in heavy rain (RC-02 then also shows "Leave 10 minutes early"), but EX-01, EX-02, EX-03 and EX-05 need the forecast at 15 mm or less.
- Everything goes into the **local Firestore emulator**, never the real project. Report rows are marked `note: TEST DATA <id>` and have no photos.

## How to run (with Jingying and Emmanuel)
On the computer with Android Studio and the app:

1. Start the emulator (one terminal, leave it open):
   ```
   firebase emulators:start --only firestore --project rainready-app
   ```
2. Let the phone or Android emulator reach it:
   ```
   adb reverse tcp:8080 tcp:8080
   ```
3. Build the app so it uses the emulator (the integrated app with Jingying's engine and live data):
   ```
   ./gradlew installDebug -Prainready.firestoreEmulator=127.0.0.1
   ```
4. In a second terminal, from the repo root:
   ```
   npm install --no-save firebase-admin@14.5.1
   export FIRESTORE_EMULATOR_HOST=127.0.0.1:8080
   node testdata/route-check/seed.js list
   node testdata/route-check/seed.js RC-01
   ```
   Each run empties the emulator, then loads that scenario, and prints what to expect.
5. On the phone: **Route check → choose the start → choose the destination**. Compare with the printed expectation, take a screenshot and fill in the results sheet.
6. Repeat step 4 and 5 for RC-02, RC-03, RC-04 (and the EX cases if time allows). The screen should update by itself after seeding (live listener). If it doesn't, note it and reopen the route check.

`node testdata/route-check/seed.js RC-03 --dry-run` shows the rows without writing anything.
