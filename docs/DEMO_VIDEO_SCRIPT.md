# RainReady demo video script, time budget, and recording plan

Target runtime is 12:00. The assignment requires 10:00 to 15:00, which leaves 3:00 under the cap and 2:00 above the minimum.
Submission target is Sat 2 Jan 2027. The hard deadline is 12:00 PM Sun 3 Jan 2027.
Record on the frozen `demo` Git tag (`docs/SCHEDULE.md`), with no code changes during recording week (21 to 27 Dec).
Scope includes Modules 1 to 4 plus `FR5.1`, `FR5.2`, and `FR5.4`. We cut the optional `FR5.3` chatbot, number-plate blur, and onboarding polish on 7 to 8 Dec 2026 (PR #32), and note them as future work rather than showing them.
**Slide deck (21 slides):** [Google Slides — RainReady_Demo_Slides](https://docs.google.com/presentation/d/1L_OAlpTSUng0RfJRSHrhC-k0Loqe7Kt-RBhuXNO-lao/edit) · Repo copy: [`docs/slides/RainReady_Demo_Slides.pptx`](slides/RainReady_Demo_Slides.pptx).

---

## 1. Master time budget and presenter schedule

| Scene | Timestamp | Duration | Presenter(s) | On-screen requirement IDs | Mode / Slide(s) |
|---|---|---|---|---|---|
| 0. Teaser opener | `0:00 to 0:30` | `0:30` | Isaac (VO) and Emmanuel (capture) | `FR2.3` | **[LIVE DEMO + TITLE]** Slide 1 overlay + emulator |
| 1. Project overview and problem | `0:30 to 1:20` | `0:50` | Isaac | `SDG 13.1`, Overview | **[SLIDES]** Slides 2–4 |
| 2A. Demo: Settings, language, and access | `1:20 to 2:10` | `0:50` | Isaac | `FR1.1`, `FR1.2`, `FR1.3`, `NFR2` | **[LIVE DEMO]** No slides (emulator capture) |
| 2B. Demo: Map and route check | `2:10 to 3:45` | `1:35` | Emmanuel | `FR2.1`, `FR2.2`, `FR2.3`, `FR5.4` | **[LIVE DEMO]** No slides (emulator on demo storm) |
| 2C. Demo: Reporting, face blur, and AI check | `3:45 to 5:20` | `1:35` | zy, Jingying | `FR3.1`, `FR3.2`, `FR3.3`, `FR5.1`, `FR5.2`, `NFR2` | **[LIVE DEMO]** No slides (dual-emulator capture) |
| 2D. Demo: Staff Admin, notices, and alerts | `5:20 to 6:40` | `1:20` | Isaac, Ker Li | `FR4.1`, `FR4.2`, `FR4.3`, `FR2.2`, `FR3.3` | **[LIVE DEMO + BROWSER]** No slides (emulators + Actions) |
| 3. Design and accessibility | `6:40 to 7:30` | `0:50` | Emmanuel | Quality rules, `FR2.1` | **[SLIDES]** Slides 5–7 |
| 4. Technical implementation | `7:30 to 8:35` | `1:05` | Jingying | `DATA_LAYOUT`, `FR2.2`, `FR3.2` | **[SLIDES]** Slides 8–10 |
| 5. Testing and NFR evidence | `8:35 to 9:45` | `1:10` | Ker Li, Jingying, zy, Emmanuel | `NFR1`, `NFR2`, `FR5.1`, `FR5.2` | **[SLIDES]** Slides 11–13 |
| 6. Stakeholder validation | `9:45 to 10:30` | `0:45` | Isaac | Survey, Usability R1 and R2 | **[SLIDES]** Slides 14–15 |
| 7. Individual contributions | `10:30 to 11:30` | `1:00` | All 5 (`~12 s` each) | GitHub and Trello evidence | **[SLIDES]** Slides 16–20 (1 slide each) |
| 8. Closing and SDG 13.1 impact | `11:30 to 12:00` | `0:30` | Isaac | `SDG 13.1`, Attribution | **[SLIDES]** Slide 21 |
| **Total** | **`0:00 to 12:00`** | **`12:00`** | **5 presenters** | **All FR1 to FR5 and NFR1 to NFR2** | **1080p 16:9 composite** |

---

## 2. Mandatory integrity rules

### 2.1 Labelled storm-simulation rule
Whenever a scene uses simulated data, including the "Simulate storm (Demo)" switch, `testdata/route-check/seed.js`, the debug `Simulate >15 mm backup` button, `rain-warning.yml` with `simulate_mm`, or `-Prainready.sampleData=true`, include both disclosures:

1. Keep this on-screen banner in the top-left corner for the full simulated clip:
   > `SIMULATED DEMO DATA — SCRIPTED STORM SCENARIO (NOT A LIVE UM ALERT)`
2. Say this spoken disclosure at the start of the simulated segment:
   > "To show how RainReady behaves during a downpour without waiting for real campus flooding, we are using our labelled storm-simulation scenario on demo data."

### 2.2 Explicit on-screen requirement badges
Per `docs/FEATURES.md`, every demo clip shows a high-contrast pill badge in the top-right corner with the active requirement ID (for example, `FR2.3: Route Check` or `NFR2: Geofence Rejection`). Isaac adds these during editing using the shared overlay template.

### 2.3 Demo reset rule between retakes
Before each recording take of Scenes 2B to 2D:

1. Run the demo-data reset script (`tools/demo-reset/demo-reset.js`), or clear the local Firestore emulator, so `reports`, `reports_private`, `notices`, and `zones` overrides start clean.
2. Open Settings, tap "Rain warning backup (Debug)", and tap "Clear local dedupe" before recording `FR4.1`.
3. Check the emulator clock, internet connection, and the `demo` debug build before pressing record.

---

## 3. Scene-by-scene script

### Scene 0: Route-check teaser opener (`0:00 to 0:30`, `0:30`)
- Presenter: Isaac (voiceover) over Emmanuel's Android emulator recording.
- Mode: **LIVE EMULATOR DEMO + TITLE OVERLAY (`Slide 1`)**
- On-screen badges: `FR2.3: "Can I get to class?"` and the `SIMULATED DEMO DATA` banner.
- Visuals: Centre-framed portrait emulator recording. A student opens RainReady on a rainy afternoon, taps "Can I get to class?", and picks Faculty of Arts and Social Sciences from KK3. Zone `Z5` (Science and APM) shows red with a confirmed fallen tree. The verdict card shows "Use safer route · +4 min · 13 min walk". Tapping "Show on map" highlights the blue alternative path (`P04`) around red `Z5`.
- Narration (Isaac, ~70 words):
  > "It is pouring at Universiti Malaya, your class starts in fifteen minutes, and campus WhatsApp groups are full of unverified rumours. Instead of guessing, RainReady answers one question: Can I get to class? Pick your destination. RainReady checks verified reports along every campus path, warns you about a confirmed fallen tree ahead, and highlights a safer detour that adds four minutes. Here is how we built it."

---

### Scene 1: Project overview and problem statement (`0:30 to 1:20`, `0:50`)
- Presenter: Isaac (camera inset and shared slides).
- Mode: **SLIDES ONLY (`Slides 2–4`)**
- On-screen badges: `SDG 13.1: Climate Action`.
- Visuals:
  - **Slide 2** shows real UM campus flooding context (photos and news citations from `Drive > Research`, such as the 15 Oct 2024 Faculty of Law and Lingkungan Budi flood) and the SDG 13 Target 13.1 icon.
  - **Slide 3** shows the 5-module overview diagram and core constraints: Android only (Kotlin and Jetpack Compose), 100% Firebase Spark free tier (no Cloud Functions, no Cloud Storage), Open-Meteo weather, and OpenFreeMap/MapLibre 2D map.
  - **Slide 4** (5 s callout) notes the 7 to 8 Dec scope cuts (optional `FR5.3` chatbot, plate blur, and onboarding polish) made ahead of the 20 Dec freeze to protect core features.
- Narration (Isaac, ~110 words):
  > "Heavy rain at UM regularly floods walkways and car parks and brings down trees. Students usually hear about hazards from scattered chat messages, or only when they walk straight into them. RainReady supports SDG 13, Target 13.1 with one shared campus hazard view across five modules: Settings and Access, Flood Map and Route Check, Verified Reporting, Alerts, and AI Privacy and Risk. We built it in Kotlin and Jetpack Compose using OpenFreeMap, Open-Meteo, and Firebase's free Spark plan at zero server cost. Before feature freeze, we cut optional extras like the chatbot and number-plate blur so we could finish and test every core safety feature."

---

### Scene 2A: Live demo of Module 1 settings, language, and access (`1:20 to 2:10`, `0:50`)
- Presenter: Isaac.
- Mode: **LIVE EMULATOR DEMO (no slides)**
- On-screen badges: `FR1.1 Language`, `FR1.2 Follow Zones`, `FR1.3 UM Sign-In & Roles`, `NFR2 Non-UM Rejection`.
- Emulator actions in order:
  1. Launch the app signed out. Show that Home, Map, and Route Check open without login (`FR1.3`).
  2. Open Settings and switch English to Bahasa Melayu (`FR1.1`). Tap Home and Map to show immediate translation (`Utama`, `Peta`, `Bolehkah saya pergi ke kelas?`, and Malay zone labels). Switch back to English or stay in the bilingual flow.
  3. Under Followed zones, tick `Z1` (FSKTM) and `Z6` (Main Library) (`FR1.2`). Open Home to show only `Z1` and `Z6` cards. Explain that unticking all zones monitors the whole campus and updates FCM topics `rain_z1` to `rain_z10` on the device.
  4. Tap "Sign in with UM email" and enter `student@gmail.com`. Show the immediate error ("Enter a valid UM email address.", `NFR2`).
  5. Sign in with a verified `@siswa.um.edu.my` account to show the student view (no Staff Admin button). Then sign in with a verified staff account listed in `admins/{uid}` to show "Staff access enabled" and "Open Staff Admin" (`FR1.3`).
- Narration (Isaac, ~115 words):
  > "Browsing the map, notices, and route check needs no login. In Settings (FR1.1), switching to Bahasa Melayu translates Home, map labels, and route verdicts right away without restarting the app. Under Followed Zones (FR1.2), students pick the zones they commute through. Those choices stay on the device, filter Home, and update Firebase alert topics automatically. Leaving everything unticked monitors all ten zones. To stop fake reports (FR1.3, NFR2), submitting reports or viewing photos requires a verified @siswa.um.edu.my or @um.edu.my account. Both the app and Firestore security rules reject Gmail addresses, and only staff in the read-only admins collection see Staff Admin."

---

### Scene 2B: Live demo of Module 2 campus map and route check (`2:10 to 3:45`, `1:35`)
- Presenter: Emmanuel.
- Mode: **LIVE EMULATOR DEMO (no slides)**
- On-screen badges: `FR2.1 2D Map & Offline Banner`, `FR2.2 Zone Colour Rules`, `FR2.3 Route Check (4 Verdicts)`, `FR5.4 Flood-Risk Score`, and the `SIMULATED DEMO DATA` banner.
- Emulator actions in order:
  1. Read the storm-simulation disclosure out loud. Open the Map tab (`FR2.1`). Show all 10 UM zones (`Z1` to `Z10`), the colour, shape (circle, triangle, octagon), word (`Clear`, `Caution`, `Flooded`), outline styles, "Updated" timestamp, OpenStreetMap credit, colour legend toggle, and grey (unconfirmed) versus red (confirmed) pins (`FR2.2`).
  2. Show the grey offline/stale banner ("Can't get new reports · Showing data from...") when data is older than 15 minutes (`FR2.1`) — capture this as a short separate cut with `"Simulate storm (Demo)"` OFF (since Demo Storm always stamps a fresh `updatedAtMillis = nowMillis`) and the emulator offline or clock advanced +16 min. Show the "What do the colours mean?" legend dialog on Home, and point to the `FR5.4` indicative flood-risk score labels on Home ("Indicative flood-risk score, not a confirmed report") and Map ("Yellow from rain: indicative flood-risk score, not a confirmed report"). Note that forecast-only risk never turns a zone red and appears in both English and Malay.
  3. Open "Can I get to class?" (`FR2.3`) with `"Simulate storm (Demo)"` active (`Z5` fallen tree red, `Z7` flood red, `Z6` heavy rain yellow) and walk through all 4 route verdicts:
     - Verdict 1 ("Go."): KK8 to FSKTM (`P01`, `Z1` high ground, all green). Point out that the card says "no problems reported" and "Based on current reports", never "all clear" or "safe".
     - Verdict 2 ("Go, take care."): LRT to Main Library (`P14`, `Z6` low ground yellow from heavy rain forecast). Shows "Leave 10 minutes early."
     - Verdict 3 ("Use safer route"): KK3 to FASS where usual path `P03` crosses red `Z5` (confirmed fallen tree). Recommends `P04` ("+4 min · 13 min walk"), names the cause ("Fallen tree confirmed..."), and highlights `P04` in blue and `P03` in dashed grey when tapping "Show on map".
     - Verdict 4 ("No safe route reported"): KK2 to FENG where both paths (`P08`, `P09`) cross red `Z7` (confirmed flood). Shows "Wait, or check official notices."
- Narration (Emmanuel, ~195 words):
  > "To show how RainReady behaves during a downpour without waiting for real campus flooding, we are using our labelled storm-simulation scenario on demo data. On our 2D OpenFreeMap canvas (FR2.1), campus is divided into ten zones. Each zone shows colour, shape, and a word: green circle for Clear, yellow dashed triangle for Caution, and red thick-bordered octagon for Flooded. The map shows the last-updated time and displays a grey offline banner if data is older than fifteen minutes. Grey unconfirmed pins never turn a zone red (FR2.2). Only confirmed reports under six hours or staff overrides do. Our rule-based flood-risk score (FR5.4) caps forecast-only warnings at yellow. Next, Can I get to class? (FR2.3) checks fourteen hand-mapped paths and returns four verdicts: Go when no problems are reported; Go, take care with a ten-minute leave-early prompt on yellow low ground; Use safer route with extra walking minutes and a blue map highlight when a confirmed fallen tree blocks the usual path; and No safe route reported when every path crosses a red zone."

---

### Scene 2C: Live demo of reporting, face blur, AI check, and confirmations (`3:45 to 5:20`, `1:35`)
- Presenters: zy (`FR3.1`, `FR3.2`, `FR3.3`, `NFR2`) and Jingying (`FR5.1` AI check).
- Mode: **LIVE EMULATOR DEMO (no slides)**
- On-screen badges: `FR3.1 Report Hazard`, `NFR2 Geofence`, `FR5.2 On-Device Face Blur`, `FR5.1 AI Photo Check`, `FR3.2 3x Confirmation`, `FR3.3 Flag & Delete`.
- Emulator actions in order:
  1. (zy, `0:15`) Try to submit a report with emulator GPS set outside UM bounds via Extended Controls. Show the immediate rejection ("You need to be on UM campus...", `NFR2`).
  2. (zy, `0:25`) Set on-campus GPS (rounded to about 20 m) and select a hazard photo that includes a volunteer's face. Show `FaceBlurProcessor` pixelating the face into hard blocks on the device (`FR5.2`), shrinking the image to at most 100 KB and 800 px with EXIF stripped, and previewing the result before upload. Note that if blurring fails, the app blocks the upload.
  3. (Isaac captures, Jingying VO, `0:25`) Turn on the opt-in AI photo check (`FR5.1`), which shows the privacy notice first and sends only `BlurredPhoto` (never the raw image). Gemini via Firebase AI Logic suggests a category (Flood, Fallen tree, or Blocked drain). Show the user overriding the suggestion or turning AI off so manual reporting works offline or if AI fails. Recording split: Isaac records this short clip on his emulator (where the App Check debug token is already registered) and sends it to Jingying to voice over.
  4. (zy, `0:30`) Submit the report. It appears on the map as a grey unconfirmed pin (`confirmCount = 1`), while the zone stays green and the route stays Go. Using two other verified UM accounts (separate emulator instances or recorded cuts), tap "Still flooded" (`FR3.2`). The Firestore transaction increments `confirmCount` from 1 to 2 to 3, even when tapped at the same time. The pin and zone turn red within 5 seconds (`NFR1`), and the open Route Check flips automatically. Briefly show "Report a problem" (`FR3.3`, where 3 flags hide photos) and a student deleting their own report on a separate unconfirmed report (keep the confirmed report active for Scene 2D's leave-now alert and "Mark fixed").
- Narration (zy and Jingying, ~195 words):
  > **zy:** "Reporting (FR3.1) enforces campus trust rules. A one-time GPS check rejects locations outside UM plus a 100-metre margin (NFR2) and rounds saved pins to twenty metres. Hazard photos run through on-device ML Kit face blur (FR5.2), compress under 100 KB, and have EXIF data stripped. If blurring fails, the app refuses to upload."
  > **Jingying:** "Our opt-in AI photo check (FR5.1) sends only the blurred photo through Firebase AI Logic to Gemini, with no API keys in the APK, to suggest Flood, Fallen tree, or Blocked drain. If the user turns AI off or goes offline, manual category selection still works."
  > **zy:** "Submitting adds a grey unconfirmed pin and stores the reporter's identity separately in reports_private. When two more verified students tap Still flooded (FR3.2), a Firestore transaction counts three unique votes and blocks duplicates or race conditions. The pin and zone turn red in real time, and active route verdicts update automatically. Students can also flag photos or delete their own report (FR3.3)."

---

### Scene 2D: Live demo of Staff Admin, official notices, and alerts (`5:20 to 6:40`, `1:20`)
- Presenters: Isaac (Staff Admin and `FR4.1` backup) and Ker Li (GitHub robot, `FR4.2` pop-up, and `FR4.3` leave-now).
- Mode: **LIVE EMULATOR DEMO + GITHUB ACTIONS BROWSER (no slides)**
- On-screen badges: `FR4.2 Official Notices`, `FR2.2 Staff Override`, `FR3.3 Mark Fixed & Cleanup`, `FR4.1 Rain Warning & Backup`, `FR4.3 Leave-Now Alert`, and the `SIMULATED DEMO DATA` banner.
- Emulator and browser actions in order:
  1. (Isaac, `0:35`) Open Staff Admin from Settings ("Open Staff Admin").
     - In the Notices tab (`FR4.2`), post a bilingual notice (English and Malay). Keep RainReady open on the student emulator so the in-app pop-up dialog triggers immediately (`StaffNoticePopup.kt`), alongside the Home card ("Official notice") and Notices tab.
     - In the Reports tab (`FR3.2`, `FR3.3`), tap "Mark fixed" on the confirmed report from Scene 2C *(record Ker Li's Step 2 `rain-warning` workflow BEFORE tapping "Mark fixed", so the live red zone triggers a genuine leave-now push without needing `simulate_red_zone`)*. Show the pin disappear, the zone return to green, and the route verdict return to Go. Briefly show the Zones tab (12-hour capped override) and Clean tab (manual 14-day photo cleanup that keeps anonymous `stats`).
  2. (Ker Li, `0:25`) With the confirmed report from Scene 2C still active (before "Mark fixed"), run the GitHub Actions `rain-warning` workflow with `dry_run = false`, `simulate_mm = 20`, and `simulate_red_zone` left blank (labelled simulation — `robot/leave-now.js` throws if `simulate_red_zone` is set without `dry_run` or `test_topic`). It sends a data-only FCM push (`eventId = rain_<endUnixSeconds>`). On the student emulator, show one bilingual English and Malay rain warning (`FR4.1`), plus the leave-now alert (`FR4.3`) naming the affected zone and alternative route for the active red zone.
  3. (Isaac, `0:20`) Explain the 5 to 9 Dec GitHub cron throttling finding (10 cron fires across 5 days). Run the WorkManager backup check (`FR4.1`) with "Simulate >15 mm backup" on the emulator, showing that the shared `(tag = "rain_warning", id = 2001)` dedupe store prevents duplicate notifications. *(Note: tapping "Simulate >15 mm backup" right after Step 2 silently suppresses a duplicate; to show the backup firing on its own first, tap "Clear local dedupe" → "Simulate >15 mm backup" once, then tap again to show zero duplicate.)*
- Narration (Isaac and Ker Li, ~175 words):
  > **Isaac:** "Verified UM staff get a four-tab Admin console. Posting a bilingual official notice (FR4.2) pushes a card to every student's Home screen, Notices tab, and pop-up, falling back to English if Malay is blank. In Reports, staff can confirm reports, review flagged photos, or tap Mark fixed (FR3.3). That clears the red zone and restores Go within seconds. Staff can also set 12-hour zone overrides (FR2.2) and run 14-day photo cleanup."
  > **Ker Li:** "On Firebase's free Spark plan, our GitHub Actions robot checks Open-Meteo every fifteen minutes (FR4.1, simulation shown). It sends bilingual rain warnings and leave-now alerts (FR4.3) when a followed zone turns red."
  > **Isaac:** "In December, GitHub throttled scheduled cron runs to ten triggers in five days. Our on-device WorkManager backup runs the same rules with a shared eventId dedupe store, so alerts still arrive on time with no duplicates."

---

### Scene 3: Design, accessibility, and cheap-phone validation (`6:40 to 7:30`, `0:50`)
- Presenter: Emmanuel.
- Mode: **SLIDES ONLY (`Slides 5–7`)**
- On-screen badges: `Design & Accessibility`.
- Visuals:
  - **Slide 5** compares the Figma prototype (`360 x 800`, Material 3) side by side with the live Compose screens.
  - **Slide 6** shows the colour-blindness simulation (deuteranopia) with circle/triangle/octagon shapes, dashed versus thick outlines, words, 156/156 text elements checked at 4.5:1 contrast or higher, 48 dp minimum tap targets, and merged TalkBack banner text.
  - **Slide 7** shows the Firebase Test Lab benchmark on a real Samsung Galaxy A03s (Android 13): OpenGL MapLibre loaded in 4.3 s (versus 6.6 s for Vulkan), panned at ~20 fps, used 142 MB RAM, and rendered all zone outline styles.
- Narration (Emmanuel, ~110 words):
  > "We designed the Material 3 interface so students can read it fast in heavy rain. Every hazard uses colour, shape, word, and border style so colour-blind users never rely on red and green alone. We checked all 156 Figma text elements for at least 4.5-to-1 contrast, kept touch targets at 48 dp or larger, and merged status banners into one sentence for TalkBack. To test on entry-level hardware, we ran MapLibre's OpenGL build on a real Samsung Galaxy A03s in Firebase Test Lab. The campus map loaded in 4.3 seconds, panned at 20 fps, and used 142 MB of RAM."

---

### Scene 4: Technical implementation and architecture (`7:30 to 8:35`, `1:05`)
- Presenter: Jingying.
- Mode: **SLIDES ONLY (`Slides 8–10`)**
- On-screen badges: `Architecture`, `Concurrency (FR3.2)`, `Free-Tier Design`.
- Visuals:
  - **Slide 8** shows the architecture diagram: static APK assets, Firestore live listeners, and Open-Meteo feed `ZoneRulesRepository.live`, which runs `ZoneColourRules.compute` for Home, Map, and `RouteChecker`.
  - **Slide 9** explains the `docs/DATA_LAYOUT.md` v1 privacy and Spark-plan design: why photos live in `reports/{id}/photos/{photoId}` (at most 100 KB Base64 JPEG) instead of paid Cloud Storage, and why `createdBy` and `reporterEmail` stay in `reports_private/{id}`.
  - **Slide 10** shows the confirmation concurrency diagram (`FR3.2`): a Firestore transaction reads `reports/{id}` and `confirmations/{uid}`, rejects duplicate UIDs, increments `confirmCount`, and sets `status` to `confirmed` at 3 or more, enforced by `firestore.rules` `existsAfter()`.
- Narration (Jingying, ~135 words):
  > "We locked one shared Firestore and asset schema early so all five modules stay in sync. Static zone polygons, 35 buildings, and 14 paths live inside the APK, which cuts daily Firestore reads and avoids paid routing APIs. Every phone runs ZoneColourRules locally inside one ZoneRulesRepository.live flow that combines overrides, six-hour reports, and Open-Meteo rain. That way Home, Map, and Route Check always agree. Because Firebase's free Spark plan has no Cloud Storage, compressed blurred photos sit in a UM-only Firestore subcollection while reporter IDs stay in reports_private. When students tap Still flooded at the same moment, a Firestore transaction keyed by UID counts each vote once, backed by atomic security rules."

---

### Scene 5: Testing and non-functional requirements evidence (`8:35 to 9:45`, `1:10`)
- Presenters: Ker Li (test strategy and `NFR1` setup), Jingying (`NFR1` speed analysis and `FR5.1` AI accuracy), zy (`NFR2` rules and privacy), Emmanuel (`NFR2` 30-photo face-blur recall).
- Mode: **SLIDES ONLY (`Slides 11–13`)**
- On-screen badges: `Testing`, `NFR1 Speed`, `NFR2 Privacy`, `FR5.1`, `FR5.2`.
- Visuals:
  - **Slide 11** (Ker Li) summarises automated tests: 191 JVM unit tests, 18 instrumented Android tests, 77 Node.js robot tests, 21 Firestore security rules tests, and 9/9 route-check scenarios (`RC-01` to `RC-04`, `EX-01` to `EX-05`).
  - **Slide 12** (Jingying) shows the `NFR1` 50-phone speed test (`<= 5 s` target) from live Cloud Firestore run `R202612191613` (`tools/nfr1-load-test/results/`, 50 listeners x 20 confirmation events = 1,000 deliveries, 0 missed): average `142.8 ms` (`0.14 s`), p95 `255 ms`, worst `297 ms` (`0.30 s`); red-zone `#c3` events averaged `136.5 ms` (worst `228 ms`); first map snapshot averaged `771 ms` (worst `830 ms`). Bottleneck finding (Jingying): Firestore transaction commits accounted for ~90% of end-to-end delay (`128.8 ms` of `142.8 ms` average; fan-out averaged `14.0 ms`), plus the first cold-start snapshot taking up to `0.83 s` before steady updates settled around `0.14 s`.
  - **Slide 13** (zy and Emmanuel) shows `NFR2` privacy and AI evaluation: non-UM rejection (Pass), out-of-campus geofence rejection (Pass), `FR5.2` 30-photo face-blur recall (**`90.3%`, 149/165 clear faces blurred** on Pixel 6 emulator, above the `>= 80%` target, `ai-tests/face-blur-30-photo-test.md`), `FR5.1` 60-photo AI category accuracy (`[PENDING: FR5.1 AI accuracy %]`), and failure-mode handling (blur failure blocks upload; AI failure falls back to manual choice).
- Narration (~155 words total across presenters):
  > **Ker Li:** "We backed our code with 191 JVM unit tests, 18 Android tests, 77 robot tests, 21 Firestore rules tests, and 9 route-check scenarios, plus live NFR benchmarks."
  > **Jingying:** "For NFR1, fifty concurrent listeners received all one thousand confirmation events with zero misses. Steady updates averaged 0.14 seconds with a 0.30-second worst case, and the first cold-start map snapshot finished within 0.83 seconds—well inside our five-second target—with Firestore transaction commits accounting for about 90 percent of the delay. On FR5.1, Gemini reached [PENDING]% accuracy, and wrong suggestions are low-risk because users can override or turn off AI."
  > **Emmanuel / zy:** "For NFR2, security rules and live tests confirmed that non-UM emails and out-of-campus GPS are rejected. Our thirty-photo FR5.2 test blurred 90.3 percent of clearly visible faces, 149 out of 165, above our 80 percent target, and the app blocks upload if blurring fails."

---

### Scene 6: Stakeholder validation (`9:45 to 10:30`, `0:45`)
- Presenter: Isaac.
- Mode: **SLIDES ONLY (`Slides 14–15`)**
- On-screen badges: `Stakeholder Validation`.
- Visuals:
  - **Slide 14** shows the UM student survey chart (`N = 30`, exported 18 Nov 2026): `96.7%` (29/30) affected by rain hazards, `96.7%` (29/30) wanted pre-class rain alerts (`24/30` accepted English or Malay), `73.3%` (22/30) likely to use route check, `83.3%` (25/30) likely to report in under 30 s, and `90%` (27/30) wanted limited location sharing (`0%` always).
  - **Slide 15** shows Usability Round 1 (3 students, Figma) and Round 2 (5 students, integrated Android build: `92%` [23/25] completed without help, `96%` [24/25] overall, 5/5 on symbols, reporting, confirming, and Malay switching, 4/5 on Route Check, `4.2/5` average ease rating), plus concrete changes made from feedback (the `03a Go` map caption explaining off-route red zones and refined Malay verdict wording) and Round 2's takeaway (making the Route Check "Change" start-location switcher clearer, plus campus-wide routing as future work).
- Narration (Isaac, ~110 words):
  > "Before writing code, we surveyed 30 Universiti Malaya students. 96.7 percent said rain hazards disrupted them at least once last semester, and 96.7 percent wanted a pre-class rain alert, with 24 of 30 accepting English or Malay. On features, 73.3 percent picked a flood map as their top single feature and 73.3 percent said they were likely to use our route check, while 83.3 percent would report if it took under 30 seconds. In Usability Round Two with five students on the live Android build, 92 percent of core tasks were completed without help, with a 4.2 out of 5 ease rating. Combined with Round One on Figma, their feedback tightened our Malay wording and off-route zone captions, and highlighted making the route-check start switcher clearer."

---

### Scene 7: Individual contributions (`10:30 to 11:30`, `1:00` total, `~12 s` each)
- Presenters: All 5 active members on camera or voiceover over their GitHub PR history and Trello logged hours (live board total across the 5 active presenters: **113 h** — Isaac `24 h`, Jingying `20 h`, Emmanuel `26 h`, zy `20 h`, Ker Li `23 h`; plus `3 h` logged on earlier cards by former member Chen Xi).
- Mode: **SLIDES ONLY (`Slides 16–20` — 1 slide per member)**
- On-screen badges: `Team Contributions` and a member name and role banner.
- Visuals: Split-screen template with the member's GitHub commit/PR screenshot and Trello hours on the left, and 3 bullet deliverables on the right.
- 12-second scripts (~24 words each):
  1. **Isaac (`10:30 to 10:42`, Slide 16, Trello: `24 h`):** "I led project management, survey and usability testing, Module 1 sign-in and bilingual settings, Staff Admin, Notices, and the WorkManager backup rain check."
  2. **Jingying (`10:42 to 10:54`, Slide 17, Trello: `20 h`):** "I set up the app architecture and data layout, built the zone colour engine and route verdict tests, finished FR5.1 AI checking, and led the NFR1 analysis."
  3. **Emmanuel (`10:54 to 11:06`, Slide 18, Trello: `26 h`):** "I designed the Material 3 Figma screens, built Home, the 2D MapLibre map, and Route Check UI, and handled FR5.4 risk scoring and face-blur testing."
  4. **zy (`11:06 to 11:18`, Slide 19, Trello: `20 h`):** "I wrote the Firestore security rules, Module 3 reporting, geofencing, confirmation transactions, report limits, the privacy section, and the storm-simulation demo controls."
  5. **Ker Li (`11:18 to 11:30`, Slide 20, Trello: `23 h`):** "I built the GitHub Actions rain-warning and leave-now robot, staff-notice pop-ups, route-check test data, usability plans, and the 50-phone NFR1 load test."

---

### Scene 8: Closing and SDG 13.1 impact (`11:30 to 12:00`, `0:30`)
- Presenter: Isaac.
- Mode: **SLIDES ONLY (`Slide 21`)**
- On-screen badges: `SDG 13.1` and `© OpenStreetMap contributors`.
- Visuals: **Slide 21** (final slide) with the RainReady logo, 3-point impact recap, future work (iOS port, dynamic pedestrian routing, water-depth estimation, JPPHB integration), attribution line (`Map data © OpenStreetMap contributors; weather via Open-Meteo`), and the 5 active presenter names.
- Narration (Isaac, ~65 words):
  > "RainReady replaces scattered campus rumours with verified, privacy-safe route advice so Universiti Malaya students can reach class safely on rainy days, supporting SDG 13, Target 13.1. Future work includes mapping more footpaths, partnering with JPPHB for live drainage sensors, and adding iOS support. We credit map data to OpenStreetMap contributors and rainfall forecasts to Open-Meteo. Thank you for watching."

---

## 4. Slide deck and visual checklist (Slides vs. Live Demo)

- **Google Slides (edit & present):** https://docs.google.com/presentation/d/1L_OAlpTSUng0RfJRSHrhC-k0Loqe7Kt-RBhuXNO-lao/edit
- **Local PPTX in repo:** [`docs/slides/RainReady_Demo_Slides.pptx`](slides/RainReady_Demo_Slides.pptx)
- Total deck: **21 slides** (16 content/title slides + 5 individual contribution slides). Slide 12 bottleneck finding and Slides 16–20 Trello hours (`24 h`, `20 h`, `26 h`, `20 h`, `23 h`) are now filled; only Slide 13's `FR5.1` AI accuracy `%` remains `[TBD]` plus screenshot/photo drop-in slots.

| Scene | Mode | Slide # | What goes on screen | Owner(s) |
|---|---|---|---|---|
| 0. Teaser opener (`0:00–0:30`) | **Live Demo + Title Card** | Slide 1 (overlay) | Full-screen emulator capture (`KK3 -> FASS` "Use safer route" on demo storm) with RainReady title card | Emmanuel (capture), Isaac (title card & VO) |
| 1. Project overview (`0:30–1:20`) | **Slides** | Slides 2–4 | **S2:** UM campus flooding photos & sources + SDG 13.1 icon · **S3:** 5-module overview & Spark-plan constraints · **S4:** 7–8 Dec scope-cut callout (5 s) | Isaac |
| 2A. Settings & access (`1:20–2:10`) | **Live Demo** | *No slides* | Emulator capture: signed-out browse, EN→BM switch, Followed zones (`Z1`, `Z6`), Gmail rejection, student vs. staff sign-in | Isaac |
| 2B. Map & route check (`2:10–3:45`) | **Live Demo** | *No slides* | Emulator capture (`Simulate storm (Demo)` ON + separate offline-banner cut): 10 zones, legend, `FR5.4` labels, all 4 route verdicts (`KK8→FSKTM`, `LRT→MainLib`, `KK3→FASS`, `KK2→FENG`) | Emmanuel |
| 2C. Reporting, blur & AI (`3:45–5:20`) | **Live Demo** | *No slides* | Emulator capture: geofence rejection, face blur preview, opt-in AI check (Isaac records for Jingying VO), 3x confirmation to red, flag & delete on a separate unconfirmed report | zy, Isaac (AI clip), Jingying (VO) |
| 2D. Staff Admin & alerts (`5:20–6:40`) | **Live Demo + Browser** | *No slides* | Staff & student emulators + GitHub Actions tab: bilingual notice + in-app pop-up, `rain-warning.yml` (`simulate_mm = 20`, blank `simulate_red_zone`) before "Mark fixed", Zones/Clean tabs, WorkManager backup dedupe | Isaac, Ker Li |
| 3. Design & accessibility (`6:40–7:30`) | **Slides** | Slides 5–7 | **S5:** Figma (`360×800`) vs. live Compose side by side · **S6:** Colour-blind sim, `156/156` contrast, `48 dp`, TalkBack · **S7:** Galaxy A03s Firebase Test Lab (`4.3 s`, `~20 fps`, `142 MB`) | Emmanuel |
| 4. Technical implementation (`7:30–8:35`) | **Slides** | Slides 8–10 | **S8:** Architecture diagram (`ZoneRulesRepository.live`) · **S9:** `DATA_LAYOUT.md` v1 privacy & Spark-plan design · **S10:** `FR3.2` transaction concurrency & `existsAfter()` rules | Jingying |
| 5. Testing & NFR evidence (`8:35–9:45`) | **Slides** | Slides 11–13 | **S11:** Automated tests (`191` JVM, `18` Android, `77` robot, `21` rules, `9/9` route-check) · **S12:** `NFR1` 50-phone chart (`R202612191613`) + bottleneck finding (filled) · **S13:** `NFR2` privacy, `FR5.2` (`90.3%`), `FR5.1` (`[TBD]%`) | Ker Li (S11), Jingying (S12), zy & Emmanuel (S13) |
| 6. Stakeholder validation (`9:45–10:30`) | **Slides** | Slides 14–15 | **S14:** UM student survey (`N=30`) charts · **S15:** Usability Round 1 & Round 2 (`92%` without help, `4.2/5` ease) + UI callout | Isaac |
| 7. Individual contributions (`10:30–11:30`) | **Slides** | Slides 16–20 | Split-screen template (×5): GitHub PR/commit screenshot + Trello hours filled (`24 h`, `20 h`, `26 h`, `20 h`, `23 h`) on left, 3 bullet deliverables on right | All 5 (1 slide each) |
| 8. Closing & SDG 13.1 (`11:30–12:00`) | **Slides** | Slide 21 | RainReady logo, 3-point impact recap, future work, `© OpenStreetMap contributors` + Open-Meteo credit, 5 presenter names | Isaac |

---

## 5. Sample-clip calibration assignments (due Sun 20 Dec 2026)

Per `docs/SCHEDULE.md`, all 5 presenting members submit one 15 to 30 second sample clip by Sun 20 Dec 2026 so Isaac can check resolution, slide alignment, audio loudness, and emulator framing before full recording starts on 21 Dec.

### Technical spec for all clips
- **Resolution and frame rate.** `1920 x 1080` (1080p), 16:9 landscape, `30 fps`, `.mp4` (H.264 video and AAC audio).
- **Audio.** Quiet indoor room, mic 15 to 20 cm away, no fan or AC hum, target loudness around `-14 LUFS`. Avoid clipping; Isaac levels the final mix.
- **Emulator screen captures.** Android Studio Screen Recording (or OBS) at 1080p portrait with "Show taps" enabled, running the `demo` debug build with a clean status bar (Wi-Fi on, battery above 50%, Do Not Disturb on except during alert scenes).
- **Slides.** Use Isaac's shared slide template (`Drive > Video > Slide_Template`).
- **File naming.** `RainReady_Sample_<Name>_2026-12-20.mp4`, uploaded to `Drive > Video > Sample_Clips`.

### Per-member sample-clip assignments

| Member | Assigned sample clip (15 to 30 s) | What Isaac checks |
|---|---|---|
| Isaac | Scene 1 opener (first 20 s of slides) and 10 s Settings English-to-Malay switch | Reference audio loudness, slide template alignment, overlay badge placement |
| Emmanuel | Scene 2B snippet: KK3 to FASS "Use safer route" and "Show on map" (20 s) | Portrait-in-landscape framing, MapLibre label and route legibility, `SIMULATED DEMO DATA` banner clearance |
| zy | Scene 2C snippet: Report screen blurred-photo preview and grey pin appearing (20 s) | Readability of blur preview, screen-recording sharpness, mic clarity |
| Jingying | Scene 4 snippet: Architecture diagram slide and 15 s voiceover (20 s) | Slide font size at 1080p, voice volume match to Isaac's reference clip |
| Ker Li | Scene 2D snippet: GitHub Actions run and bilingual notification pop-up on emulator (20 s) | Browser zoom readability of Actions log, notification shade text sharpness |

---

## 6. Recording-week execution and backup plan (20 Dec 2026 to 2 Jan 2027)

| Dates | Milestone | Owner(s) | Exit criteria |
|---|---|---|---|
| Sun 20 Dec | Feature freeze, `demo` Git tag, sample clips submitted, all `[PENDING]` NFR/AI/usability numbers filled | All 5 | Frozen debug build running on recording emulators; Isaac approves all 5 sample clips |
| Mon 21 to Tue 22 Dec | Practice runs 1 and 2 (full rough assembly) | All 5 | Complete usable backup video exists early; timing stays inside 10:00 to 15:00 |
| Wed 23 to Sun 27 Dec | Final scene-by-scene recording | All 5 | Clean retakes uploaded to `Drive > Video > Final_Clips`, with reset run between demo takes |
| Mon 28 Dec to Thu 1 Jan | Editing, requirement-ID overlays, simulation banners, and team review | Isaac (edit), All 5 (review) | Every demo scene shows its FR/NFR ID; simulated clips are labelled; audio is levelled; runtime is 10:00 to 15:00 |
| Sat 2 Jan 2027 | Submit final video | Isaac | Submitted 24 hours before the 12:00 PM Sun 3 Jan 2027 hard deadline |

### Recording-day contingencies
- **Network fallback.** Use campus Wi-Fi as primary, with a tested personal mobile hotspot as backup.
- **Emulator fallback.** Keep spare local emulator snapshots and pre-recorded clips ready if an emulator stalls or drops network mid-take. (Real entry-level hardware evidence is already covered by Emmanuel's Firebase Test Lab Samsung Galaxy A03s run in Scene 3.)
- **Firebase quota check.** Jingying checks Firebase Spark daily read/write headroom the day before recording starts (`docs/SCHEDULE.md`).
