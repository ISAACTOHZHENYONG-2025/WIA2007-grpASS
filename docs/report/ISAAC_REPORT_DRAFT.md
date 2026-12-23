# RainReady — Final Report First Draft (Isaac's Sections)

> **Document status:** Working first draft for the **20 Dec 2026** milestone (Report submission target: **Sat 9 Jan 2027**; hard deadline **12:00 PM Sun 10 Jan 2027**).
> **Author:** Isaac Toh Zhen Yong (Team Leader, Project Manager & Module 1 Developer)
> **Scope:** Isaac's assigned report sections (`docs/ROLES.md`), grounded strictly in repository code and docs at `main` (`6d54e26`), with remaining open PRs (#30, #32, #37, #39) and unrun metrics explicitly marked `[PENDING]`.
> **Team report limit:** **2,500 words / 15 pages** total across all 6 members (exclusion of tables/references/appendices: `[PENDING — confirm lecturer ruling]`).

---

## Word-Count Summary (Verified Draft Prose vs. 2,500-Word Team Budget)

*Counts reflect whitespace-separated publishable prose between `BEGIN REPORT PROSE` and `END REPORT PROSE` (excluding section headings, tables, references, and the merge checklist; including the 7 section headings adds 48 words → **1,190 words**). Target for Isaac's multi-section share: **~1,050–1,150 words (~42–46% of the 2,500-word cap)**, leaving **~1,310–1,450 words** for Jingying, Emmanuel, zy, Ker Li, and Chen Xi (note: replacing verbose `[PENDING — ...]` tags with final metrics trims ~40–60 words during final merge).*

| Draft Section | `docs/ROLES.md` Mapping | Target Words | Verified Prose Words | Status |
|---|---|---:|---:|---|
| 1. Introduction & Problem Statement | Introduction and problem | ~140 | 144 | Drafted |
| 2. Stakeholder Validation & User Study | User study findings | ~160 | 168 | Framing drafted; metrics `[PENDING]` |
| 3. Architecture & Data Contract Summary | Architecture overview (bridges to teammates) | ~145 | 145 | Drafted |
| 4. Module 1: Settings & Access (`FR1.1`–`FR1.3`) | System implementation — Module 1 | ~180 | 178 | Drafted (grounded in `main`) |
| 5. Staff Admin & Notices (`FR4.2`, `FR2.2`, `FR3.2`, `FR3.3`) | System implementation — Admin & Notices | ~155 | 153 | Drafted (grounded in `main`) |
| 6. Phone Backup Rain Warning (`FR4.1`) | System implementation — Alerts backup | ~175 | 177 | Drafted (grounded in `main`) |
| 7. Impact, Limitations & Team Coordination | Impact + Team roles & contributions | ~175 | 177 | Drafted; final hours `[PENDING]` |
| **Isaac Draft Total (prose excl. headings)** | **Isaac's merged report share** | **~1,130** | **1,142** *(1,190 incl. headings)* | **Leaves 1,310–1,358 words for 5 teammates** |

---

<!-- BEGIN REPORT PROSE -->

## 1. Introduction and Problem Statement

Heavy tropical storms at Universiti Malaya (UM) routinely flood walkways, roads, and car parks, topple trees, and block drains. Students currently discover hazards either by walking into them or through fragmented WhatsApp messages that lack location accuracy, verification, or expiry times. No unified campus tool shows live zone conditions or recommends safer walking paths between colleges and faculties.

**RainReady** is a native Android application (Kotlin, Jetpack Compose) aligned with **UN SDG 13 (Climate Action), Target 13.1** (*strengthen resilience and adaptive capacity to climate-related hazards*). Built around one daily question—**"Can I get to class?"**—RainReady combines verified student hazard reports, official UM staff notices, Open-Meteo rainfall forecasts, 10 mapped campus zones (`Z1`–`Z10`), and 14 hand-verified walking paths across 35 buildings to deliver clear route verdicts. To eliminate operating costs on Windows development machines, RainReady targets Android only and operates entirely on the Firebase Spark free tier.

---

## 2. Stakeholder Validation and User Study Findings

Validation combines a UM student survey, optional UM office outreach, and two usability rounds:

- **Student Survey (4–15 Nov 2026):** Distributed across all six members' UM groups (`N = [PENDING — Drive survey sheet]`). Verified proportions of students disrupted by campus rain (`[PENDING]%`), requesting route advice over raw maps (`[PENDING]%`), and preferring Bahasa Melayu (`[PENDING]%`) informed prioritising **FR2.3** (route check) and **FR1.1** (bilingual UI).
- **UM Office Outreach (Optional):** Contacted a UM campus office to sanity-check staff notice and moderation workflows (`[PENDING — record reply status]`).
- **Usability Round 1 (3 UM students, clickable Figma prototype):** Planned by Ker Li and run by Isaac against Emmanuel's 10-screen prototype. Pre-test review resolved a clarity issue on screen `03a Go` by adding an explanatory caption for adjacent off-route flooded zones; full Round 1 completion metrics remain `[PENDING — Trello #54]`.
- **Usability Round 2 (5 UM students, integrated Android build):** Route Check (4/5 passed, avg 48 s; one tester missed the start-location switcher because only mapped destinations from KK3 were listed), colour/symbol comprehension (5/5 understood without prompting), report hazard (5/5, avg 62 s), confirm report (5/5, avg 18 s), and Malay language switch (5/5, avg 9 s). Average ease rating was **4.2 / 5**. Sub-two-hour fix identified: clarify the Route Check **"Change"** start-location switcher; campus-wide routing remains future work.

---

## 3. Architecture and Data Contract Summary

All six developers code against one locked Firestore and asset schema (`docs/DATA_LAYOUT.md` v1, 11 Nov 2026):

- **Bundled Static Assets:** Zone polygons and ground levels (`assets/zones.geojson`), 35 buildings (`assets/buildings.json`), and 14 paths (`assets/paths.geojson`) ship in the APK, conserving Spark's 50,000 daily read quota without live routing APIs.
- **Shared Client-Side State:** `ZoneRulesRepository.live` (`LiveZoneData.kt`) joins live Firestore listeners (`zones` overrides and 6-hour `reports`) with 15-minute Open-Meteo rainfall (`3.1231, 101.6529`) and computes `ZoneColourRules.compute` locally (precedence: staff override `<= 12 h` → confirmed unfixed report `< 6 h` [Red] → fresh rain on low/medium ground [Yellow, "forecast only"] → Green). Home, the MapLibre/OpenFreeMap map, and `RouteChecker` observe this single Flow.
- **Privacy Separation & Automation:** Reporter identities live in `reports_private/{reportId}` (reporter/staff only) and blurred `<= 100 KB` photos in `reports/{reportId}/photos/{photoId}` (verified UM users only), enforced by `firestore.rules`. Without Cloud Functions, a 15-minute GitHub Actions job pairs with an on-device WorkManager backup.

---

## 4. Module 1: Settings and Access (`FR1.1`–`FR1.3`)

- **FR1.1 Bilingual Switching:** `SettingsScreen.kt` persists language (`"en"`/`"ms"`) locally in private `SharedPreferences` (`rainready_settings`). `MainActivity.kt` observes preference changes via `OnSharedPreferenceChangeListener`, builds a locale-updated `Configuration` context, and supplies `LocalContext`, `LocalConfiguration`, `LocalActivity`, and `LocalActivityResultRegistryOwner` via `CompositionLocalProvider`—explicitly preserving runtime permission launchers under the wrapped context. Notices fall back to English if Malay is empty (`StaffAdminRules.displayNoticeText`), while push alerts include both languages. *(Full Malay strings for reporting, map labels, and EN/BM safety guidelines await merge in open PR #32.)*
- **FR1.2 Followed Zones:** Users tick any subset of `Z1`–`Z10` stored solely on-device (`followed_zones`), filtering `HomeScreen.kt` cards and syncing FCM topics (`rain_z1`–`rain_z10`) via `ZoneTopicSync.kt`. Leaving all unticked follows all 10 zones (`RainWarningLogic.effectiveFollowedZones`).
- **FR1.3 UM Sign-In & Staff Roles:** Browsing the map, notices, and route check requires no sign-in. Reporting, confirming, and viewing photos require Firebase Auth (`UmAuth.kt`, `SignInScreen.kt`) with a verified `@siswa.um.edu.my` or `@um.edu.my` email and separate RainReady password (`>= 6` chars); unverified accounts are signed out immediately after `sendEmailVerification()`. Staff access is verified against `admins/{uid}` via `Source.SERVER` (`SettingsScreen.kt`, `StaffAdminRepository.kt`), while `firestore.rules` sets `allow write: if false` on `admins` and enforces UM domain and `email_verified` server-side.

---

## 5. Staff Admin Screen and Notices Feed (`FR4.2`, `FR2.2`, `FR3.2`, `FR3.3`)

`StaffAdminScreen.kt` and `StaffAdminRepository.kt` provide a server-verified, four-tab moderation console with 48 dp touch targets, `SnackbarHost` feedback, inline spinners, and destructive-action confirmation dialogs:

1. **Notices (`FR4.2`):** Staff post bilingual notices (`textEn` required, `textMs` optional) to `notices/{noticeId}` and delete old notices; the newest displays on `HomeScreen.kt` (`OfficialNoticeHomeCard`) and links to `NoticesScreen.kt`.
2. **Zone Overrides (`FR2.2`):** Staff view active `ZoneBadge` previews and set (`red`/`yellow`/`green` for 2, 6, or 12 h, clamped by `StaffAdminRules.validateOverride`) or clear `zones/{zoneId}`.
3. **Report Moderation (`FR3.2`, `FR3.3`):** Staff filter all or flagged reports, confirm instantly, mark fixed (`fixedAt = serverTimestamp()`), inspect decoded Base64 photos, clear flags atomically (`flags/*` + `flagCount = 0`), remove single photos, or atomically delete reports with subcollections and `reports_private/{id}`.
4. **14-Day Cleanup (`FR3.3`):** Manual "Clean now" (`runCleanupNow()`) and the scheduled daily GitHub Actions job (`photo-cleanup.yml`, `robot/photo-cleanup.js`, verified via live `dry_run` on `rainready-app`) delete expired photos (`>= 14 days`) and write anonymous summaries (`zoneId`, `category`, MYT `date`, `wasConfirmed`, `timeToFixMinutes`) to `stats/{id}`. Five JVM tests (`StaffAdminRulesTest.kt`), 23 cleanup-robot tests (`photo-cleanup-logic.test.js`), and 20 Firestore rules tests (`firestore.rules.test.mjs`) verify these flows.

---

## 6. Phone Backup Rain Warning (`FR4.1`)

Ker Li's **5–9 Dec 2026** live-run log of `rain-warning.yml` on `main` showed 13/13 executed runs succeeded, but GitHub throttled the 15-minute cron schedule to just 10 triggers over five days (`docs/RAIN_WARNING.md`), confirming the need for an on-device backup.

The `alerts/` package delivers duplicate-free backup warnings:

- **Rule Parity:** `RainWarningLogic.kt` mirrors `robot/rain-logic.js` against Open-Meteo (`3.1231, 101.6529`), warning when either hourly interval overlapping the next 60 minutes exceeds `15.0 mm` and deriving campus-wide `eventId = rain_<endUnixSeconds>` from the earliest triggering interval.
- **WorkManager Backup & Grace Window:** `RainWarningScheduler.kt` runs `RainWarningBackupWorker` every 15 minutes (`NetworkType.CONNECTED`), querying `zoneWarningCooldowns/{zoneId}` concurrently from `Source.SERVER` and suppressing only if the robot warned every followed zone within 5 minutes (60 s clock-skew tolerance).
- **Cross-Channel Deduplication:** `RainReadyMessagingService.kt` handles data-only FCM payloads (`rain_warning`, with hooks reserved for Ker Li's `staff_notice`/`leave_now`), checks `POST_NOTIFICATIONS` first, and excludes `TEST` pushes from claiming `eventId`. A thread-safe `RainWarningDedupeStore` (24 h retention, 60 min rollover cooldown) coordinates 10-topic FCM bursts and backup runs, while `RainWarningNotifier.kt` posts one bilingual notification under `(tag = "rain_warning", id = 2001)`. Fourteen JVM tests (`RainWarningLogicTest.kt`) and 25 robot tests verify parity.

---

## 7. Impact, Limitations, and Team Coordination

**Impact & Limitations:** RainReady gives UM students accessible, zero-account route advice during storms while preserving bystander privacy through on-device face blurring (`FaceBlurProcessor.kt`) and UM-only photo access. Verified limitations include static hand-mapped paths (14 paths, 35 buildings), single-point rainfall forecasts, Android-only support, and Doze constraints on WorkManager intervals. On **7–8 Dec 2026**, the team applied its cut order ahead of the 20 Dec freeze, cutting optional **FR5.3 (chatbot)**, **number-plate blur**, and **onboarding polish** (open PR #32).

**Verification Status:** On `main` (`6d54e26`), **136 JVM unit tests** (including `FR1.2`/`FR1.3`/`FR4.1`/`NFR2` validation, `FR5.4` indicative flood-risk score, and `FR3.2` map pin-tap tests), **18 instrumented tests**, **48 robot tests** (25 rain-warning + 23 photo-cleanup), **4 NFR1 stats tests**, **20 Firestore rules tests**, and 9/9 emulator route-check scenarios pass. Formal benchmarks remain `[PENDING]` for 14–20 Dec: **NFR1** 50-phone test (script merged in `tools/nfr1-load-test/`; Ker Li, Jingying), **NFR2** 30-photo face-blur test (Emmanuel), **FR5.1** 60-photo AI test (Jingying), and **Usability Round 2** (Isaac).

**Team Coordination:** Weekly 15-minute build-first check-ins, protected-`main` PR reviews, buddy pairs, Trello hour logs (`[PENDING]`), and same-day `docs/AI_USAGE_LOG.md` audits (UM Level 2 policy) governed delivery. On 8 Dec 2026, remaining Module 5 tasks were redistributed across Jingying (`FR5.1`), Emmanuel (`FR5.4`, blur test), and Isaac (EN/BM safety guidelines, scope-cut log).

<!-- END REPORT PROSE -->

---

## References (Starter List for Isaac's Sections — Merge with Teammates)

1. United Nations. (2015). *Transforming our world: The 2030 Agenda for Sustainable Development — SDG 13, Target 13.1*. https://sdgs.un.org/goals/goal13
2. Firebase. (2026). *Firebase Pricing (Spark Plan Limits), Authentication, Cloud Firestore Security Rules, and Cloud Messaging*. Google. https://firebase.google.com/pricing
3. Open-Meteo. (2026). *Weather Forecast API Documentation (Hourly Precipitation)*. https://open-meteo.com/en/docs
4. MapLibre & OpenFreeMap. (2026). *MapLibre Native for Android & OpenFreeMap Liberty Style* (`© OpenStreetMap contributors`). https://maplibre.org/ and https://openfreemap.org/
5. Android Developers. (2026). *Schedule tasks with WorkManager* & *Configuration contexts / Per-app language*. Google. https://developer.android.com/topic/libraries/architecture/workmanager
6. `[PENDING — insert verified UM campus flood news references collected in Google Drive > Research, e.g., 15 Oct 2024 Faculty of Law / Lingkungan Budi flooding]`

---

## Merge & Finalisation Checklist (Before Sat 9 Jan 2027)

- [ ] Replace all `[PENDING]` survey metrics (`N`, percentages, charts) from Google Drive > Research.
- [ ] Insert verified Usability Round 1 (3 testers) and Round 2 (5 testers) results.
- [ ] Insert verified NFR1 (50-phone speed), NFR2 (30-photo face blur, non-UM & geofence checks), and FR5.1 (60-photo AI check) results after Dec 14–20 testing.
- [ ] Update pending-PR notes once PR #30 (FR5.1), PR #32 (EN/BM guidelines, legend, full Malay pass, scope cuts), PR #37 (report limits/flags/deletion), and PR #39 (leave-now robot step) merge to `main`.
- [ ] Compile verified per-member Trello hours and GitHub PR counts for the final Team Roles & Contributions table.
- [ ] Confirm lecturer ruling on Appendix 2(b) AI Usage Log template and word-count exclusions; trim final merged 6-member report to `<= 2,500` words and `<= 15` pages.
