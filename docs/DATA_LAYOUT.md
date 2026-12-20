# RainReady app: Data layout

**Status:** LOCKED v1. Locked on Wed 11 Nov 2026 by Jingying and zy (`23110482@siswa.um.edu.my`).  
**Owner:** Jingying (with zy).  
**Last updated:** 11 Nov 2026 (incorporating zy's security rules and report-flow review from `zy_data-layout-review_2026-11-11` based on `DATA_LAYOUT_DRAFT.md` and `PLAN (team decisions)`).  
After the lock, any change to a field name or collection needs Jingying's approval (pull request review).

---

## 1. What this file is

This file defines what data the app stores, what each piece is called, and how the pieces link together. Everyone writes code against the same names, so the app does not break because two people used different names.

Words used:
- **collection**: a folder of records in Firestore (like a sheet in Excel)
- **document**: one record (one row)
- **field**: one piece of information in a record (one column)
- **row name / ID**: the unique name of a record

---

## 2. Naming rules (LOCKED)

- Field names use `camelCase`: `zoneId`, `createdAt`, `buildingId`.
- IDs come from Emmanuel's files: zones `Z1` to `Z10`; buildings use his short codes (`FSKTM`, `MAINLIB`, `KK8`, ...).
- Positions are written `lat, lng` (latitude first). Note: GeoJSON files list longitude first (`[lng, lat]`).

---

## 3. Stored in Firestore (changes while the app is running)

### 3.1 `zones` (live staff override state only)
Each phone computes the displayed zone colour locally from active confirmed reports + `staffOverride` + rain forecast (Decision 1 = Option B, per `PLAN (team decisions)` Section 4). Only staff (admins) write to `zones`.

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `zoneId` (row name) | text | Unique ID of the zone (`Z1` to `Z10`) | `Z6` | FR2.1 |
| `staffOverride` | text | Colour set by staff (`green` / `yellow` / `red`), or empty (`""`) | `red` | FR2.2 |
| `staffOverrideUntil` | time | When the override ends (max 12 hours from set time) | `2026-11-20 22:00` | FR2.2 |
| `updatedAt` | time | Last time this row changed | `2026-11-20 10:08` | FR2.1 |

### 3.2 `reports` (public map pin metadata — text only)
Readable by everyone (including unauthenticated users checking routes in Demo Scene 2). Contains no reporter identity (stored in `reports_private/{reportId}`) and no raw photo data (stored in `reports/{reportId}/photos/{photoId}`).

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `reportId` (row name) | text | Unique ID of the report | `R001` | FR3.1 |
| `zoneId` | text | Which zone it belongs to (`Z1` to `Z10`) | `Z6` | FR3.1, FR2.2 |
| `category` | text | `flood` / `fallen tree` / `blocked drain` | `flood` | FR3.1, FR5.1 |
| `note` | text | Short note from the reporter | `Water at the entrance` | FR3.1 |
| `lat, lng` | two numbers | Position rounded to about 20 m (must be inside UM + 100 m margin) | `3.12, 101.65` | FR3.1, NFR2 |
| `createdAt` | time | When it was reported (confirmed reports go stale after 6 hours) | `2026-11-20 10:00` | FR3.1, FR2.2 |
| `status` | text | `unconfirmed` / `confirmed` / `fixed` | `unconfirmed` | FR3.2, FR3.3 |
| `confirmCount` | number | Number of confirmations (starts at 1 for reporter; updated in a transaction; `status = confirmed` at `>= 3` or staff confirm) | `1` | FR3.2 |
| `photoCount` | number | Number of photos attached (1 to 3) | `2` | FR3.1 |
| `flagCount` | number | Number of distinct students who flagged the photo (`>= 3` hides photos until staff review) | `0` | FR3.3 |
| `fixedAt` | time | When staff marked it fixed (empty/null if not fixed) | empty | FR3.3 |

### 3.3 `reports_private` (reporter identity — admin and reporter only)
**Path:** `reports_private / {reportId}`

Because Firestore cannot hide a single field inside a publicly readable document, reporter identity lives in this separate top-level collection (per `PLAN (team decisions)` Section 5 and Week 1 guide). Readable only by the reporter (`resource.data.createdBy == request.auth.uid`) and admins. Used to verify ownership when a student deletes their own report (FR3.3) and to enforce the "5 reports per person per day" limit (FR3.1).

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `reportId` (row name) | text | Matches `reports/{reportId}` | `R001` | FR3.1, FR3.3 |
| `createdBy` | text | Firebase Auth UID of the reporter | `uid_ali_123` | FR3.1, NFR2 |
| `reporterEmail` | text | Verified UM email of the reporter | `23110482@siswa.um.edu.my` | FR1.3, NFR2 |
| `createdAt` | time | When the report was created (for 5/day limit query) | `2026-11-20 10:00` | FR3.1 |

### 3.4 `photos` (inside each report — signed-in UM users only)
**Path:** `reports / {reportId} / photos / {photoId}`

Loaded only when a signed-in UM user opens a report (and hidden if the parent report's `flagCount >= 3` until staff clear the flags). Stored in Firestore because Cloud Storage for Firebase requires the paid Blaze plan (Default bucket and billing requirements for Cloud Storage; Firebase Pricing).

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `photoId` (row name) | text | Photo slot ID (`p1`, `p2`, or `p3`) | `p1` | FR3.1 |
| `imageBase64` | text | Shrunk JPEG (`<= 100 KB`, max `800 px`, EXIF stripped, faces blurred on-device before upload) | `/9j/4AAQSkZJRg...` | FR3.1, FR5.2, NFR2 |
| `widthPx` | number | Image width in pixels (max 800) | `800` | FR3.1 |
| `heightPx` | number | Image height in pixels (max 800) | `600` | FR3.1 |
| `createdAt` | time | When uploaded (deleted 14 days after fixed/created by GitHub robot) | `2026-11-20 10:00` | FR3.3 |

### 3.5 `confirmations` (inside each report)
**Path:** `reports / {reportId} / confirmations / {userId}`

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `userId` (row name) | text | Firebase Auth UID of the person who confirmed. Using `userId` as the row name guarantees one person = one row = one vote. | `uid_bala_456` | FR3.2 |
| `createdAt` | time | When they tapped "still flooded" | `2026-11-20 10:05` | FR3.2 |

When a student confirms, a Firestore Transaction creates `confirmations/{userId}`, increments `confirmCount` on `reports/{reportId}`, and sets `status = "confirmed"` if `confirmCount >= 3`. Staff confirm instantly, setting `status = "confirmed"` directly.

### 3.6 `flags` (inside each report)
**Path:** `reports / {reportId} / flags / {userId}`

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `userId` (row name) | text | Firebase Auth UID of the student who flagged the photo (1 flag vote per person) | `uid_chen_789` | FR3.3 |
| `reason` | text | Short reason (`face visible` / `wrong place` / `spam`) | `face visible` | FR3.3, NFR2 |
| `createdAt` | time | When flagged | `2026-11-20 10:12` | FR3.3 |

### 3.7 `notices` (official staff announcements)

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `noticeId` (row name) | text | Unique ID | `N01` | FR4.2 |
| `textEn` | text | English message | `Library closed due to flooding` | FR4.2, FR1.1 |
| `textMs` | text | Malay message (can be empty; English is shown then) | `Perpustakaan ditutup kerana banjir` | FR1.1, FR4.2 |
| `createdAt` | time | When it was posted | `2026-11-20 09:30` | FR4.2 |

### 3.8 `admins` (staff role lookup)
Edited by Isaac in the Firebase Console. Used by `firestore.rules` and the app to unlock the staff admin screen.

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `uid` (row name) | text | Firebase Auth UID of the staff account | `uid_staff_01` | FR1.3, FR3.3 |
| `email` | text | Staff email address | `staff_demo@um.edu.my` | FR1.3 |
| `role` | text | `staff` or `admin` | `admin` | FR1.3 |
| `addedAt` | time | When added | `2026-11-11 18:00` | FR1.3 |

### 3.9 `stats` (anonymous record kept after 14-day photo clean-up)
Written when the GitHub robot (or admin "clean now" button) cleans up expired reports after 14 days (per `PLAN (team decisions)` Section 5 & 6.4).

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `statId` (row name) | text | Matches old `reportId` | `R001` | FR3.3 |
| `zoneId` | text | Zone ID (`Z1` to `Z10`) | `Z6` | FR3.3 |
| `category` | text | `flood` / `fallen tree` / `blocked drain` | `flood` | FR3.3 |
| `date` | text | Date reported (`YYYY-MM-DD`) | `2026-11-20` | FR3.3 |
| `wasConfirmed` | boolean | Whether the report reached confirmed status | `true` | FR3.3 |
| `timeToFixMinutes` | number | Minutes from `createdAt` to `fixedAt` (null if never marked fixed) | `85` | FR3.3 |

### 3.10 `zoneWarningCooldowns` (last rain warning per zone)
Written only by the GitHub rain-warning robot (service account / Admin SDK), and only after FCM accepts the warning. Phones can read it but never write it (`firestore.rules`: read for valid zone IDs, `allow write: if false`), so Isaac's WorkManager backup check can see when the robot last warned a zone. One document per zone. Added 21 Nov 2026 (Ker Li, PR #14).

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `zoneId` (row name) | text | Zone ID (`Z1` to `Z10`), same as the document name | `Z6` | Rain-warning logic |
| `lastWarningSentAt` | time (Firestore Timestamp) | Server time of the last rain warning FCM accepted for this zone. The robot skips the zone for 60 minutes after this | `2026-11-20 15:05` | Rain-warning logic |

Note: no eventId field is stored here. The team's dedupe design (24 Nov) keeps eventId only in the FCM message data.

### 3.11 `zoneRedAlerts` (leave-now alert state per zone)
Written and read only by the GitHub robot's leave-now step (service account / Admin SDK). **No client access**: phones do not need it (`firestore.rules`: `allow read, write: if false`; rule and a test that client read and write are both denied in zy's rules PR). One document per zone. Separate from `zoneWarningCooldowns`: the rain cooldown never stops a leave-now alert. Design by Jingying (11 Dec 2026), added 11 Dec 2026 (Ker Li).

How it is used on each robot run (every 15 min, see `docs/RAIN_WARNING.md`):
- Zone red (same rule as the app: active staff override first, else a confirmed, unfixed report under 6 h old) and `isRedAlerted` is not true → send one `leave_now` message to that zone's topic, and **only after FCM accepts it** set `isRedAlerted = true`.
- Zone not red → set `isRedAlerted = false`, so a later red is a new alert.

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `zoneId` (row name) | text | Zone ID (`Z1` to `Z10`), same as the document name | `Z5` | FR4.3 |
| `isRedAlerted` | true/false | True while the current red period has already had its leave-now alert | `true` | FR4.3 |
| `redEventId` | text | ID of the current red period's alert, `red_<zoneId>_<unixSeconds>`, where the seconds are when the red cause started: the `createdAt` of the latest active confirmed report, or the zone's `updatedAt` for a staff red override. The same red period always gives the same ID. Same value as `eventId` in the FCM data | `red_Z5_1796968935` | FR4.3 |
| `lastLeaveNowSentAt` | time (Firestore Timestamp) | Server time of the last leave-now alert FCM accepted for this zone. Only set after a successful send | `2026-12-11 14:05` | FR4.3 |
| `updatedAt` | time (Firestore Timestamp) | Server time of the robot's last change to this row | `2026-12-11 14:20` | FR4.3 |

Limitations: a zone that goes red → not red → red again between two robot runs is not seen as a new red period. Reports whose ID starts with `LOADTEST_` (the NFR1 load test) or `DEMO_STORM_` (the seeded demo storm, `tools/demo-reset`) are ignored by the leave-now step; the rules do not stop a user from choosing such an ID, which is acceptable for now.

---

## 4. Stored inside the app as static files (LOCKED — Decision 5 = Option A)

These do not change while the app is running. Bundling them inside the app (`assets/`) saves Firestore daily reads (50,000/day Spark limit per Firebase Pricing) and avoids Firestore's restriction on nested coordinate lists. Source: Emmanuel's drafts (9 and 10 Nov 2026), to be verified on campus in Week 3.

### 4.1 Static zones (`assets/zones.geojson`)

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `zoneId` | text | Zone ID (`Z1` to `Z10`) | `Z8` | FR2.1 |
| `name` | text | Zone name | `South-east: KK1, Law, Exam Hall, KL Gate` | FR2.1 |
| `groundLevel` | text | `low` / `medium` / `high` (guess from elevation data until Week 3 walk) | `low` | FR2.1, FR2.2, FR5.4 |
| `groundHeightM` | number | Ground height in metres, optional | `52` | FR2.1 |
| `shape` | list of lists | Polygon coordinates (`[[lng, lat], ...]`) in GeoJSON | `[[[101.657, 3.115], ...]]` | FR2.1 |

### 4.2 Buildings (`assets/buildings.json`)

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `buildingId` | text | Short code from Emmanuel (35 buildings) | `MAINLIB` | FR2.3 |
| `name` | text | Building name | `Main Library` | FR2.3 |
| `zoneId` | text | Which zone it is in | `Z6` | FR2.3 |
| `lat, lng` | two numbers | Position (to check on campus in Week 3; KK13 is uncertain) | `3.1203, 101.6543` | FR2.3 |
| `groundHeightM` | number | Optional | `58` | FR2.3 |

### 4.3 Paths (`assets/paths.json`)

| Field | Type | Meaning | Example | Requirement |
| :--- | :--- | :--- | :--- | :--- |
| `pathId` | text | Unique ID (14 paths: 10 usual + 4 alternatives) | `P01` | FR2.3 |
| `fromBuildingId` | text | Start building ID | `FSKTM` | FR2.3 |
| `toBuildingId` | text | End building ID | `MAINLIB` | FR2.3 |
| `zoneIds` | list | Zones the path passes (inside zone or within 3 m of edge for >= 25 m) | `["Z1", "Z2", "Z6"]` | FR2.3 |
| `walkingMinutes` | number | Walking time in minutes (75 m/min draft; timed on campus in Week 3) | `9` | FR2.3 |
| `isUsual` | boolean | `true` = usual path; `false` = alternative skipping a flooded zone | `true` | FR2.3 |

---

## 5. Name mapping (Emmanuel's names to this layout)

| Emmanuel's current name | Layout name | Note |
| :--- | :--- | :--- |
| `zone_id` | `zoneId` | Used in `zones` and `buildings` |
| `ground_level_guess` | `groundLevel` | Still a guess until Week 3 campus walk |
| `id` (buildings) | `buildingId` | Short building code |
| `coordinates [lng, lat]` | `lat, lng` | Swapped in app/Firestore (lat first); kept `[lng, lat]` inside raw GeoJSON geometry |
| `fill`, `stroke`, ... | *(not stored)* | Colours are computed dynamically by the app from zone state |

---

## 6. Locked decisions summary (11 Nov 2026)

| # | Question | Option A | Option B | Locked Decision | Decided By |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | Where is the zone colour worked out? | Stored in `zones` | Computed on each phone (+ GitHub robot uses same rule) | Option B (computed on each phone & robot) | Jingying, zy |
| 2 | How to check "5 reports/person/day, 1/zone/hour"? | Query active `reports` / `reports_private` | Keep a counter per person | Option A (query active documents; deleting frees slot) | Jingying, zy |
| 3 | How to count confirmations? | Count rows in `confirmations` only | Also keep `confirmCount` on `reports` via Transaction | Option B (`confirmCount` + `confirmations/{userId}` in a Transaction) | Jingying, zy |
| 4 | Where are photos stored? | Inside free Firestore (`reports/{id}/photos/{photoId}`) | Cloud Storage (requires paid Blaze plan) | Option A (Firestore `photos` subcollection, `<= 100 KB` JPEG Base64) | Isaac, zy, Jingying |
| 5 | Where do fixed data live? | Bundled inside the app as static files | In Firestore | Option A (inside the app as static files) | Jingying, Emmanuel, zy |
| 6 | Naming style | `camelCase` | `snake_case` | Option A (`camelCase`) | Jingying, Emmanuel |

---

## 7. Change process after the lock

1. Open a pull request that changes `docs/DATA_LAYOUT.md` and the code together.
2. Tag Jingying (and zy if it affects `reports`, `photos`, `confirmations`, or `firestore.rules`) as reviewer.
3. Jingying checks the change against the other modules (reports, alerts, AI, map) before approving.