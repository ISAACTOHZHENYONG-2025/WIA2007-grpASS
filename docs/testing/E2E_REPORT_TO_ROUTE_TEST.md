# End-to-End Report-to-Route Verification Protocol

> **Trello Card:** `[Isaac + Ker Li] Test report-to-route flow end to end` (`https://trello.com/c/fFokUduI`, currently in `Old Task`)
> **Owners:** Isaac Toh (Module 1, Staff Admin) & Ker Li (QA Lead, Alerts) — with Jingying, Emmanuel, and zy supporting integration fixes
> **Requirements Covered:** `FR1.1`, `FR1.3`, `FR2.1`, `FR2.2`, `FR2.3`, `FR3.1`, `FR3.2`, `FR3.3`, `FR5.2`, `NFR1` (preview latency), `NFR2` (auth & geofence)
> **Codebase Baseline Checked:** `main` commit `cfb7179` (includes PR #16, #17, #19, #21–#29, #31)

---

## 1. Objective

Verify the complete RainReady hazard lifecycle across real app screens, Firestore security rules, live snapshot listeners, zone colour rules, and route-check verdicts:

```text
Submit report (unconfirmed, grey pin, zone Green, verdict Go.)
  ──▶ Confirm x3 (students) OR Staff instant confirm
        ──▶ Pin turns Red + Zone turns Red live (≤ 5 s)
              ──▶ Route verdict flips live (Use safer route / No safe route reported)
                    ──▶ Staff Mark Fixed OR Staff Zone Override Set/Clear
                          ──▶ Zone clears back to Green + Verdict returns to Go.
```

---

## 2. Pre-Test Integration Readiness (Verified on `main` `cfb7179`)

Before scheduling the joint test session, review these code-verified integration statuses:

| Component | Status on `main` (`cfb7179`) | Notes |
|---|---|---|
| Report submission (`Map → Report` FAB → `ReportScreen` → `ReportRepository.submitReport`) | **Ready** | Writes `reports/{id}`, `reports_private/{id}`, `confirmations/{uid}`, `photos/p1..p3` atomically with `FaceBlurProcessor`. *(Note: `main` uses image picker/drop; live camera & moderation polish are in open PR #33.)* |
| Live zone listeners & rules (`FirestoreZoneFeed` → `ZoneRulesRepository.live` → `ZoneColourRules`) | **Ready** | Automatically updates Home, Map, and Route Check without app restart. |
| Route check live verdicts (`RouteCheckScreen` + `SampleRouteChecker`) | **Ready** | Observes `map.map`; verified 9/9 scenarios (`RC-01`–`RC-04`, `EX-01`–`EX-05`). |
| Staff Admin instant confirm, mark fixed & zone overrides (`Settings → Open Staff Admin`) | **Ready** | `StaffAdminScreen` + `StaffAdminRepository` verified against `firestore.rules`. |
| **Student 3x confirmation UI from Map pin tap** | **BLOCKER (Not yet wired)** | `ReportDetailConfirmationCard.kt` and `ReportRepository.confirmReport()` exist and pass rules/unit tests, **but `CampusMapView.kt` / `MapScreen.kt` does not yet wire a pin-tap listener to open `ReportDetailConfirmationCard`** (and open PR #33 does not modify `MapScreen.kt` or `CampusMapView.kt`). |

### Practical Execution Split
- **Track A (Executable immediately on `main`):** Run `E2E-01`, `E2E-02`, `E2E-04`, `E2E-05`, `E2E-06`, `E2E-07`, `E2E-08`, `E2E-09`, `E2E-10`, `E2E-11`, `E2E-12` end to end using **Staff Admin instant confirmation**.
- **Track B (Student 3x confirmation — `E2E-03`):**
  - **UI Run:** Blocked until pin-tap → `ReportDetailConfirmationCard` sheet wiring is merged into `MapScreen.kt` / `CampusMapView.kt` (log under Section 7 Defect/Blocker Log and assign to Emmanuel + zy).
  - **Interim Backend/Rules Verification (runnable today):** Verify the 3-student transaction and live route transition automatically using Section 4.3 (`firestore.rules.test.mjs`, `ConfirmationSafetyTest`, and `LiveDataEmulatorTest`).

---

## 3. Test Environment, Accounts & Deterministic Campus Coordinates

### 3.1 Devices & Accounts Required
- **Phone / Emulator A (Reporter + Viewer):** Signed in as verified UM Student 1 (`@siswa.um.edu.my`), plus test switching to signed-out viewer state.
- **Phone / Emulator B (Student 2 + Live Viewer):** Verified UM Student 2 (`@siswa.um.edu.my`) — also used unauthenticated to observe live Map/Route Check updates and time propagation latency.
- **Phone / Emulator C (Student 3 / Staff):** Verified UM Student 3 (`@siswa.um.edu.my`) for Track B, and a verified UM account listed in `admins/{uid}` for Staff Admin steps.
- **Test photo:** One photo containing a clearly visible volunteer face (or printed test portrait) to verify `FR5.2` on-device pixelation preview before upload. *(Never commit real face photos to Git; store evidence in Google Drive `Testing/`.)*

### 3.2 Deterministic Target Zones & Trips (Immune to Rain Interference)
Chosen from `app/src/main/assets/zones.geojson` and `app/src/main/assets/paths.geojson`:

| Test Trip | Paths Checked | Target Report Zone | Ground Level | Sample On-Campus GPS (for Mock GPS / Campus Standpoint) | Why Chosen |
|---|---|---|---|---|---|
| **`KK3 → FASS`** | Usual `P03` (`Z2, Z5, Z4`, 9 min)<br>Alt `P04` (`Z2, Z4`, 13 min) | **`Z5`** (*Science and APM*) | `high` | `3.12190, 101.65391` *(near `FSCI`)* | `Z5` is `high` ground so live Open-Meteo rain never turns `Z5` yellow. Red `Z5` triggers **`Use safer route`** (`P04`, `+4 min`). *(Requires live rain `<= 15.0 mm/h` so medium-ground `Z2`/`Z4` stay Green.)* |
| **`KK8 → FSKTM`** | Only `P01` (`Z1`, 7 min) | **`Z1`** (*FSKTM*) | `high` | `3.12821, 101.65069` *(near `FSKTM`)* | Purely `high` ground — stays Green at **any** live rain level. Red `Z1` triggers **`No safe route reported`**. |
| **`LRT → MAINLIB`** | Only `P14` (`Z8, Z6`, 23 min) | **`Z6`** (*Main Library and DTC*) | `low` | *(Staff override only — no GPS needed)* | Staff `yellow` override on `Z6` tests **`Go, take care.`** without `"Leave 10 minutes early"` (assuming live rain `< 5.0 mm/h`). |
| *(Negative test)* | N/A | Outside UM geofence | N/A | `3.10000, 101.65000` *(south of `MIN_LAT = 3.1119`)* | Verifies `NFR2` out-of-campus rejection in `ReportLocation.kt` and `firestore.rules`. |

### 3.3 Important Code-Verified Operational Rules (Read Before Running)
1. **1-Report-Per-Zone-Per-Hour Limit (`ReportRepository.kt`):** Submitting a second report in the same zone within 60 minutes fails with `"A report was already posted for this zone in the last hour."` Use **`Z5`** for Track A and **`Z1`** for Track B (or delete the earlier report / wipe the local Firestore emulator between runs).
2. **5-Reports-Per-Person-Per-Day Limit (`ReportRepository.kt`):** Deleting your own report frees the slot.
3. **Mode 1 Auth Behaviour (`LiveZoneData.kt`):** Building with `-Prainready.firestoreEmulator=127.0.0.1` redirects **Firestore only** (`FirestoreSetup.useEmulatorIfAsked()`); **Firebase Auth still authenticates against live Firebase Auth**. Sign in with a real verified UM account, then add its UID to `admins/{uid}` in the local Firestore Emulator UI (`http://127.0.0.1:4000/firestore`) for Staff Admin testing.

---

## 4. Environment Setup Commands

### 4.1 Mode 1 — Local Firestore Emulator (Recommended First Pass)
Run in **Terminal 1** (keep open) from repo root:
```powershell
firebase emulators:start --only firestore --project rainready-app
```
Run in **Terminal 2** (with Android emulator or USB phone connected):
```powershell
adb reverse tcp:8080 tcp:8080
.\gradlew.bat installDebug "-Prainready.firestoreEmulator=127.0.0.1"
```
To grant Staff Admin access in the local emulator, create document `admins/<your-real-firebase-auth-uid>` (fields: `uid`, `email`, `role: "admin"`) via Emulator UI (`http://127.0.0.1:4000/firestore`) or REST API.

To wipe emulator data cleanly between runs:
```powershell
Invoke-RestMethod -Method Delete "http://127.0.0.1:8080/emulator/v1/projects/rainready-app/databases/(default)/documents"
```

### 4.2 Mode 2 — Live Firebase Project (`rainready-app`) (Final Multi-Phone Pass)
Install standard debug build (no emulator flag) on all test phones:
```powershell
.\gradlew.bat installDebug
```
- Confirm live Open-Meteo rain on Home (`<= 15.0 mm/h` for `KK3 → FASS`, any level for `KK8 → FSKTM`).
- Keep report notes clearly tagged `TEST E2E — <date>` and complete **`E2E-12` cleanup** immediately after recording evidence so test pins do not remain on the live campus map.

### 4.3 Interim Automated Verification (Track B Rules & Live Listener Baseline)
While waiting for Map pin-tap → `ReportDetailConfirmationCard` UI wiring, run these automated checks (against the running Firestore emulator + connected emulator/device) and attach output to the test log:
```powershell
# 1. Pure confirmation & staff rules JVM tests
.\gradlew.bat testDebugUnitTest --tests "my.edu.um.rainready.ConfirmationSafetyTest" --tests "my.edu.um.rainready.StaffAdminRulesTest" --tests "my.edu.um.rainready.RouteVerdictEngineTest"

# 2. Firestore rules tests (3x student confirmation, duplicate vote block, staff confirm, moderation, cleanup)
Set-Location firebase\rules-tests
$env:FIRESTORE_EMULATOR_HOST = "127.0.0.1:8080"
npm test

# 3. Instrumented live-listener E2E test (report -> Z1 red -> KK8->FSKTM No safe route -> fixed -> Go.)
Set-Location ..\..
.\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=my.edu.um.rainready.LiveDataEmulatorTest"
```

---

## 5. Step-by-Step Verification Procedure

Execute in exact sequence. Capture a timestamped screenshot (or short screen clip) at every step marked **[Screenshot]**.

### Step 1 (`E2E-01`) — Clean Baseline Verification
1. Open RainReady on **Phone B (signed out)** — confirm **no login prompt** appears (`FR1.3`).
2. Check **Home**: verify `"Updated"` timestamp is current and no grey offline banner appears (`FR2.1`).
3. Open **Map**: confirm `Z1` and `Z5` are **Green** (circle + `"Clear"`), with no test pins.
4. Open **"Can I get to class?"**:
   - Check **`KK3 → FASS`** → expect **`Go.`** (`P03`, ~9 min walk, `"Based on current reports"`). **[Screenshot]**
   - Check **`KK8 → FSKTM`** → expect **`Go.`** (`P01`, ~7 min walk).
5. Leave **Phone B** open on **`KK3 → FASS` verdict screen** (or switch between Map and Verdict) to verify live reactivity.

### Step 2 (`E2E-02`) — Submit Unconfirmed Hazard Report (`FR3.1`, `FR5.2`)
1. On **Phone A**, go to **Settings → Sign in with UM email** and sign in with verified Student 1 (`@siswa.um.edu.my`).
2. Set location inside **`Z5`** (stand near Faculty of Science, or set mock GPS to `3.12190, 101.65391`).
3. Open **Map → tap `Report` FAB** (`ReportScreen`).
4. Tap **`Use my location`** → verify `"Location captured"`.
5. Select category **`Fallen tree`** (or **`Flood`**), enter note: `TEST E2E Z5 fallen tree near FSCI`.
6. Attach 1 photo containing a clearly visible face → wait for **`Blurring...`** → verify face is pixelated in the blurred preview (`FR5.2`). **[Screenshot]**
7. Tap **`Submit Report`** → verify screen navigates back with no error.
8. Verify on **Phone B (Map + Route Check)**:
   - A **grey unconfirmed pin** appears in `Z5` (position rounded ~20 m).
   - `Z5` **remains Green** (circle + `"Clear"`).
   - **`KK3 → FASS` remains `Go.`** (`FR2.2`: unconfirmed reports never change zone colour or verdict). **[Screenshot]**
9. *(Optional Firestore Console / Emulator check)*: Confirm `reports/{id}` has `status = "unconfirmed"`, `confirmCount = 1`, NO `createdBy`/`reporterEmail`/`imageBase64`; confirm `reports_private/{id}` has `createdBy` and `reporterEmail`; confirm `reports/{id}/photos/p1` exists (`<= 100 KB`).

### Step 3A (`E2E-03`) — Student 3x Confirmation (`FR3.2`) *(Track B — Execute once pin-tap UI is wired)*
1. On **Phone B** (signed in as verified Student 2, GPS inside UM), tap the **grey pin** in `Z5` to open `ReportDetailConfirmationCard`.
2. Verify it shows `Status: unconfirmed (1 / 3 confirmations)`. Tap **`Still flooded`**.
   - Expect: `"Thanks! Confirmation recorded (2/3)."`, button changes to **`Confirmed`** (disabled).
   - Verify `Z5` is **still Green**, pin is **still grey**, and **`KK3 → FASS` is still `Go.`**. **[Screenshot]**
3. *(Duplicate-vote check)* Reopen the same pin as Student 2 → verify **`Confirmed`** button remains disabled (and rules/transaction reject a second vote by the same UID).
4. On **Phone C** (signed in as verified Student 3, GPS inside UM), open the same grey pin and start a stopwatch as you tap **`Still flooded`** (3rd confirmation).
   - Expect: `confirmCount = 3`, `status = "confirmed"`. Proceed immediately to **Step 4 (`E2E-05`)** to record live propagation time!

### Step 3B (`E2E-04`) — Staff Instant Confirmation (`FR3.2`) *(Track A — Executable immediately on `main`)*
1. On **Phone C** (signed in as verified UM staff account on `admins/{uid}`), open **Settings** → verify `"Staff access enabled"` → tap **`Open Staff Admin`**.
2. Open the **`Reports`** tab → locate the unconfirmed `TEST E2E` report in `Z5` (or submit a fresh report in **`Z1`** at `3.12821, 101.65069` if `Z5` was already confirmed in Step 3A).
3. Start a stopwatch on **Phone B** (watching Map or Route Check) and tap **`Confirm`** on Phone C.
   - Expect snackbar `"Confirmed <reportId>."` and card status flips to **`confirmed`**. **[Screenshot]**

### Step 4 (`E2E-05`) — Zone Turns Red Live (`FR2.2`, `NFR1` Latency Preview)
1. Observe **Phone B** *without restarting or refreshing the app*:
   - Stop stopwatch the moment the pin turns **Red** and the target zone turns **Red** (thick red outline + octagon + `"Flooded"` on Map; Red zone card at top of Home).
   - Record elapsed seconds in Section 6 (target: **`<= 5.0 s`**). **[Screenshot]**

### Step 5 (`E2E-06` & `E2E-07`) — Route Verdict Changes Live (`FR2.3`)
1. **`E2E-06` (`Z5` Red → `KK3 → FASS`):**
   - Check **`KK3 → FASS`** on **Phone B**:
     - Verdict card automatically updates from `Go.` to **`Use safer route`**.
     - Shows **`+4 min · 13 min walk`**.
     - Cause line names the report category and zone (e.g., `"Fallen tree confirmed in Science and APM"`).
     - Shows `"Based on current reports, updated <time>"` and official-instructions disclaimer. **[Screenshot]**
   - Tap **`Show on map`** → verify **solid blue `P04`** and **dashed grey `P03`** with chip `"Route to Faculty of Arts and Social Sciences"` + `"Clear route"`. **[Screenshot]**
2. **`E2E-07` (`Z1` Red → `KK8 → FSKTM`):**
   - Using a confirmed report in **`Z1`** (submitted via `3.12821, 101.65069` and confirmed), check **`KK8 → FSKTM`** on **Phone B**:
     - Verdict updates from `Go.` to **`No safe route reported`**.
     - Body reads `"Every path to this building crosses an unsafe zone. Wait, or check official notices."`
     - `P01` is dashed grey (no recommended blue path). **[Screenshot]**

### Step 6 (`E2E-08`) — Staff Marks Report Fixed & Zone Clears (`FR3.3`, `FR2.2`)
1. Keep **Phone B** on the Map or Route Check verdict screen.
2. On **Phone C** (`Staff Admin → Reports`), tap **`Mark fixed`** on the confirmed `Z5` (and `Z1`) report.
   - Expect snackbar `"Marked <reportId> fixed."` and report status becomes **`fixed`** (with `fixedAt` server timestamp).
3. Observe **Phone B** *without restarting*:
   - Red pin disappears from Map.
   - Target zone reverts to **Green** (circle + `"Clear"`).
   - **`KK3 → FASS`** and **`KK8 → FSKTM`** automatically revert to **`Go.`**. Record clearing latency in Section 6. **[Screenshot]**

### Step 7 (`E2E-09`) — Staff Zone Override Set & Clear (`FR2.2`)
1. On **Phone C**, switch to **`Staff Admin → Zones`**.
2. Select **`Z5`**, colour **`Flooded` (red)**, duration **`2h`**, tap **`Set override`**.
   - Verify active preview card displays Red `ZoneBadge` + `"Active until <time>"`.
   - Verify **Phone B**: Home shows `"Set by staff"` on `Z5`, Map turns `Z5` Red, and **`KK3 → FASS`** flips to **`Use safer route`**. **[Screenshot]**
3. Tap **`Clear override`** on `Z5` → verify **Phone B** clears `Z5` to **Green** and **`KK3 → FASS`** reverts to **`Go.`**.
4. *(Optional caution check, requires live rain `< 5.0 mm/h`)*: Set **`Z6`** override **`Caution` (yellow)** for `2h` → verify **`LRT → MAINLIB`** shows **`Go, take care.`** **without** `"Leave 10 minutes early."` → tap **`Clear override`** on `Z6`.

### Step 8 (`E2E-10`) — Bilingual Verdict & Map Parity (`FR1.1`)
1. While a zone is Red (e.g., during Step 5 or Step 7), open **Settings → Bahasa Melayu** on **Phone B**.
2. Re-open **Home**, **Map**, and **Route Check (`KK3 → FASS`)**:
   - Expect Malay tabs (`Utama`, `Peta`, `Notis`, `Tetapan`), Malay verdict (`"Guna laluan lebih selamat"` or `"Tiada laluan selamat dilaporkan"`), and `"Berdasarkan laporan semasa"`. **[Screenshot]**
3. Switch back to **English**.

### Step 9 (`E2E-11`) — Negative Trust & Security Checks (`NFR2`, `FR1.3`, `FR3.1`)
1. **Non-UM Sign-In:** Sign out on Phone A → attempt `test@gmail.com` on `SignInScreen` → expect immediate rejection (`"Enter a valid UM email address."`).
2. **Out-of-Campus Geofence:** Sign in as Student 1 → set mock GPS to `3.10000, 101.65000` (outside UM) → tap **`Use my location`** on `ReportScreen` → expect rejection (`"You need to be on UM campus to submit a report."`).
3. **Non-Staff Admin Lockout:** Confirm Student 1 does **not** see `"Open Staff Admin"` in Settings; confirm `firestore.rules` blocks Student 1 from writing to `zones`, `notices`, or `admins` (verified in `firestore.rules.test.mjs`).

### Step 10 (`E2E-12`) — Post-Test Cleanup (Mandatory for Mode 2 Live Firebase)
1. In **Staff Admin → Reports**, tap **`Delete report`** (and confirm dialog) on every `TEST E2E` report created during this session so `reports`, `reports_private`, `photos`, `confirmations`, and `flags` are completely removed.
2. In **Staff Admin → Zones**, confirm no test overrides remain active on `Z1`, `Z5`, or `Z6`.
3. Verify on **Phone B** that all zones reflect real current conditions with zero test pins.

---

## 6. Evidence Recording Table

Fill this table during the joint run and archive screenshots in **`Google Drive > Testing > E2E_Report_to_Route_<YYYY-MM-DD>/`**.

**Run Metadata:**
- **Date / Time (MYT):** `[PENDING]`
- **Git Commit / Build Tag:** `[PENDING — e.g. main cfb7179 or demo tag]`
- **Environment Mode:** `[ ] Mode 1 (Local Firestore Emulator)` / `[ ] Mode 2 (Live rainready-app)`
- **Testers Present:** `[ ] Isaac` `[ ] Ker Li` `[ ] Other: _______`
- **Devices Used:** Phone A: `_______` | Phone B: `_______` | Phone C: `_______`
- **Live Open-Meteo Forecast on Home During Run:** `_____ mm/h`

| Test ID | Step / Scenario | Track | Expected Outcome | Actual Outcome | Latency (s) | Pass / Fail / Blocked | Screenshot / Evidence Filename |
|---|---|---|---|---|---:|---|---|
| **E2E-01** | Clean baseline (`KK3 → FASS`, `KK8 → FSKTM`, signed out) | A | No login required; Z1/Z5 Green; both trips `Go.` | | — | `[PENDING]` | `E2E-01_baseline.png` |
| **E2E-02** | Submit report in `Z5` w/ face photo | A | Face blurred in preview; grey pin in `Z5`; `Z5` stays Green; `KK3 → FASS` stays `Go.` | | — | `[PENDING]` | `E2E-02_submit_grey_pin.png` |
| **E2E-03** | Student 2 & 3 confirm (`1→2→3`), duplicate vote blocked | B | Count `2` stays grey/Green; duplicate rejected; count `3` flips `status = confirmed` | | — | `[BLOCKED until pin-tap UI wired]` | `E2E-03_student_3x_confirm.png` |
| **E2E-04** | Staff instant confirm (`Staff Admin → Reports → Confirm`) | A | Report flips immediately to `confirmed` | | — | `[PENDING]` | `E2E-04_staff_confirm.png` |
| **E2E-05** | Live zone turns Red on Viewer Phone B (no restart) | A | Pin Red; zone Red/octagon/`Flooded` within `<= 5.0 s` | | `[PENDING]` | `[PENDING]` | `E2E-05_zone_red_live.png` |
| **E2E-06** | Live route verdict change: `KK3 → FASS` (`Z5` Red) | A | Verdict flips to `Use safer route` (`P04`, `+4 min`); blue `P04` / grey `P03` on map | | `[PENDING]` | `[PENDING]` | `E2E-06_safer_route_map.png` |
| **E2E-07** | Live route verdict change: `KK8 → FSKTM` (`Z1` Red) | A | Verdict flips to `No safe route reported`; `P01` dashed grey | | `[PENDING]` | `[PENDING]` | `E2E-07_no_safe_route.png` |
| **E2E-08** | Staff marks report fixed → zone clears | A | Pin removed; zone returns Green; verdicts return `Go.` live | | `[PENDING]` | `[PENDING]` | `E2E-08_fixed_zone_clear.png` |
| **E2E-09** | Staff zone override set & clear (`Z5` Red, optional `Z6` Yellow) | A | `"Set by staff"` on Home; verdict flips & reverts on Clear | | `[PENDING]` | `[PENDING]` | `E2E-09_staff_override.png` |
| **E2E-10** | Bilingual parity (`EN → BM`) during active Red state | A | Malay tabs, zone labels, and verdict wording shown | | — | `[PENDING]` | `E2E-10_malay_verdict.png` |
| **E2E-11** | Negative checks (non-UM email, outside-UM GPS, non-staff) | A | All 3 rejected cleanly | | — | `[PENDING]` | `E2E-11_negative_checks.png` |
| **E2E-12** | Post-test cleanup (live Firebase only) | A | All `TEST E2E` reports & overrides deleted; map clean | | — | `[PENDING]` | `E2E-12_cleanup_verified.png` |
| **AUTO-01** | Interim Track B automated checks (`ConfirmationSafetyTest`, `firestore.rules.test.mjs`, `LiveDataEmulatorTest`) | B (interim) | All unit, rules (20/20), and live-emulator (3/3) tests pass | | — | `[PENDING]` | `AUTO-01_terminal_log.txt` |

---

## 7. Defect & Blocker Log

| ID | Date Found | Related Test | Severity | Description | Assigned Owner | Linked PR / Status |
|---|---|---|---|---|---|---|
| **BLK-01** | 2026-12-10 *(code inspection)* | `E2E-03` (`FR3.2`) | **High** | Tapping a report pin on `MapScreen` / `CampusMapView` does not yet open `ReportDetailConfirmationCard` on `main` (`cfb7179`) or open PR #33, preventing UI-only Student 2 & 3 confirmations. | Emmanuel + zy | `[OPEN — wire pin click → confirmation sheet before 20 Dec freeze]` |
| **DEF-01** | | | | | | |
| **DEF-02** | | | | | | |

---

## 8. Trello Card Sign-Off Checklist (`https://trello.com/c/fFokUduI`)

Before moving `[Isaac + Ker Li] Test report-to-route flow end to end` from `Old Task` → `Review` → `Done`:
- [ ] All Track A tests (`E2E-01`, `E2E-02`, `E2E-04`–`E2E-12`) executed and marked Pass (or defects logged with linked fix PRs).
- [ ] `BLK-01` resolved (pin-tap confirmation UI merged) AND `E2E-03` (Student 3x confirmation) passed end to end.
- [ ] All screenshots + automated logs uploaded to `Google Drive > Testing > E2E_Report_to_Route_<date>/`.
- [ ] Comment posted on Trello card `fFokUduI` with outcomes, blockers, linked PRs, Drive link, and logged hours for Isaac and Ker Li.
