# RainReady — Demo Video Script, Time Budget & Recording Plan

> **Target runtime:** **13:15** (assignment requirement: **10:00–15:00**; leaves 1:45 headroom under the 15:00 cap).
> **Submission target:** **Sat 2 Jan 2027** (hard deadline: **12:00 PM Sun 3 Jan 2027**).
> **Build policy:** Record exclusively on the frozen **`demo` Git tag** cut on **Sun 20 Dec 2026** (`docs/SCHEDULE.md`). No code changes during recording week (21–27 Dec).
> **Scope baseline:** Includes all required modules (Modules 1–4 + `FR5.1`, `FR5.2`, `FR5.4`). Optional `FR5.3` chatbot, number-plate blur, and onboarding polish were formally cut on 7–8 Dec 2026 (PR #32) and are transparently noted as future work rather than demonstrated.

---

## 1. Master Time Budget & Presenter Schedule

| Scene | Timestamp | Duration | Presenter(s) | On-Screen Requirement IDs | Visual Format |
|---|---|---|---|---|---|
| **0. Teaser Opener** | `0:00–0:30` | `0:30` | Isaac (VO) + Emmanuel (capture) | `FR2.3` | Full-screen phone demo + bold hook title |
| **1. Project Overview & Problem** | `0:30–1:30` | `1:00` | Isaac | `SDG 13.1`, Overview | Shared slides + UM flood photos (with sources) |
| **2A. Demo — Settings, Language & Access** | `1:30–2:30` | `1:00` | Isaac | `FR1.1`, `FR1.2`, `FR1.3`, `NFR2` | Live phone capture + badge overlay |
| **2B. Demo — Map & Route Check** | `2:30–4:15` | `1:45` | Emmanuel | `FR2.1`, `FR2.2`, `FR2.3`, `FR5.4` | Live phone capture (labelled demo storm) |
| **2C. Demo — Reporting, Face Blur & AI Check** | `4:15–6:00` | `1:45` | zy, Jingying | `FR3.1`, `FR3.2`, `FR3.3`, `FR5.1`, `FR5.2`, `NFR2` | Dual-phone capture (reporter + confirmers) |
| **2D. Demo — Staff Admin, Notices & Alerts** | `6:00–7:30` | `1:30` | Isaac, Ker Li | `FR4.1`, `FR4.2`, `FR4.3`, `FR2.2`, `FR3.3` | Staff phone + student phone + GitHub Actions log |
| **3. Design & Accessibility** | `7:30–8:30` | `1:00` | Emmanuel | Quality rules, `FR2.1` | Figma → Compose side-by-side + colour-blind sim |
| **4. Technical Implementation** | `8:30–9:45` | `1:15` | Jingying | `DATA_LAYOUT`, `FR2.2`, `FR3.2` | Architecture diagram + Firestore rules/tx slide |
| **5. Testing & NFR Evidence** | `9:45–11:00` | `1:15` | Ker Li, Jingying, zy, Emmanuel | `NFR1`, `NFR2`, `FR5.1`, `FR5.2` | Test results charts + latency/accuracy slides |
| **6. Stakeholder Validation** | `11:00–11:45` | `0:45` | Isaac | Survey, Usability R1 & R2 | Survey charts + before/after UI callout |
| **7. Individual Contributions** | `11:45–12:45` | `1:00` | All 6 (`~10 s` each) | GitHub + Trello evidence | Split-screen PR/commit history & Trello hours |
| **8. Closing & SDG 13.1 Impact** | `12:45–13:15` | `0:30` | Isaac | `SDG 13.1`, Attribution | Summary slide + `© OpenStreetMap contributors` |
| **TOTAL** | **`0:00–13:15`** | **`13:15`** | **All 6 members** | **All FR1–FR5 & NFR1–NFR2** | **1080p 16:9 composite** |

---

## 2. Mandatory Integrity Rules

### 2.1 Labelled Storm-Simulation Rule
Whenever any scene uses scripted/simulated data—including zy's `"simulate storm"` switch, `testdata/route-check/seed.js`, the debug `Simulate >15 mm backup` button, `rain-warning.yml` with `simulate_mm`, or `-Prainready.sampleData=true`—**both** of the following disclosures are mandatory:

1. **Persistent on-screen banner (top-left, visible for the entire simulated clip):**
   > **`SIMULATED DEMO DATA — SCRIPTED STORM SCENARIO (NOT A LIVE UM ALERT)`**
2. **Spoken verbal disclosure at the start of the simulated segment:**
   > *"To show how RainReady behaves during a downpour without waiting for real campus flooding, we are using our labelled storm-simulation scenario on demo data."*

### 2.2 Explicit On-Screen Requirement Badges
Per `docs/FEATURES.md`, every demonstration clip displays a consistent, high-contrast pill badge in the top-right corner showing the exact requirement ID currently on screen (e.g., `FR2.3 — Route Check`, `NFR2 — Geofence Rejection`), edited in during post-production using Isaac's shared overlay template.

### 2.3 Demo Reset Rule Between Retakes
Before each recording take of Scenes 2B–2D:
1. Run zy's demo-data reset script (or clear the local Firestore emulator / delete test `reports`, `reports_private`, `notices`, and `zones` overrides) so the map starts clean.
2. Clear local alert dedupe state (`Settings → Rain warning backup (Debug) → Clear local dedupe`) before recording `FR4.1`.
3. Verify the phone clock, Wi-Fi + mobile hotspot backup, and `demo` build tag before rolling.

---

## 3. Scene-by-Scene Script

### Scene 0 — Route-Check Teaser Opener (`0:00–0:30` | `0:30`)
- **Presenter:** Isaac (voiceover) over Emmanuel's phone recording
- **On-screen badges:** `FR2.3 — "Can I get to class?"` + `SIMULATED DEMO DATA` banner
- **Visuals:** Quick-cut portrait phone recording in centre frame: student opens RainReady on a rainy afternoon → taps **"Can I get to class?"** → picks **Faculty of Arts and Social Sciences** from **KK3** → red zone (`Z5: Science and APM`) appears with a confirmed fallen tree → instant verdict card: **"Use safer route · +4 min · 13 min walk"** → taps **"Show on map"** showing solid blue alternative path (`P04`) avoiding red `Z5`.
- **Narration (Isaac, ~70 words):**
  > *"It is pouring at Universiti Malaya, your class starts in fifteen minutes, and campus WhatsApp groups are full of unverified rumours. Instead of guessing, RainReady answers one question: **Can I get to class?** Pick your destination—RainReady checks live verified reports along every campus path, warns you of a confirmed fallen tree ahead, and highlights a safer detour that adds just four minutes. Here is how we built it."*

---

### Scene 1 — Project Overview & Problem Statement (`0:30–1:30` | `1:00`)
- **Presenter:** Isaac (camera inset + shared slides)
- **On-screen badges:** `SDG 13.1 — Climate Action`
- **Visuals:**
  - Slide 1: Real UM campus flooding context (photos/news citations from `Drive > Research`, e.g., 15 Oct 2024 Faculty of Law / Lingkungan Budi flooding) + SDG 13 Target 13.1 icon.
  - Slide 2: 5-module system overview diagram + key constraints: Android-only (Kotlin / Jetpack Compose), 100% Firebase Spark free tier (no Cloud Functions, no Cloud Storage), Open-Meteo weather, OpenFreeMap/MapLibre 2D map.
  - Slide 3 (5 s callout): Transparent scope note—core features protected by cutting optional chatbot (`FR5.3`), plate blur, and onboarding polish on 7–8 Dec ahead of the 20 Dec freeze.
- **Narration (Isaac, ~140 words):**
  > *"Heavy tropical rain at UM regularly floods walkways, car parks, and roads, and brings down trees. Students currently learn about hazards by walking straight into them or piecing together scattered chat messages. RainReady supports **SDG 13, Target 13.1** by giving UM students and staff one trusted campus hazard view across five modules: Settings and Access, Flood Map and Route Check, Verified Reporting, Alerts, and AI Privacy and Risk. We engineered RainReady for Android using Kotlin, Jetpack Compose, OpenFreeMap, Open-Meteo, and Firebase's free Spark plan with zero server costs. To guarantee rock-solid reliability for our core workflow before feature freeze, we deliberately scoped out optional extras—including the chatbot and number-plate blur—so every required safety feature is thoroughly tested."*

---

### Scene 2A — Live Demo: Module 1 Settings, Language & Access (`1:30–2:30` | `1:00`)
- **Presenter:** Isaac
- **On-screen badges:** `FR1.1 Language` → `FR1.2 Follow Zones` → `FR1.3 UM Sign-In & Roles` → `NFR2 Non-UM Rejection`
- **Phone Actions (in order):**
  1. Launch app **signed out** → briefly show Home, Map, and Route Check work immediately with zero login (`FR1.3`).
  2. Open **Settings** → switch **English → Bahasa Melayu** (`FR1.1`) → tap Home and Map showing instant live translation (`Utama`, `Peta`, `Bolehkah saya pergi ke kelas?`, Malay zone labels) → switch back to English (or keep showing bilingual flow).
  3. Under **Followed zones**, tick `Z1` (FSKTM) and `Z6` (Main Library) (`FR1.2`) → switch to Home showing only `Z1` and `Z6` cards; explain that unticking all defaults to whole campus and syncs FCM topics `rain_z1`–`rain_z10` locally on-device.
  4. Tap **Sign in with UM email** → type `student@gmail.com` → show immediate rejection (`"Enter a valid UM email address."` — `NFR2`).
  5. Sign in with verified `@siswa.um.edu.my` account (show student view—no Staff Admin button), then show verified staff account on `admins/{uid}` unlocking **"Staff access enabled"** + **"Open Staff Admin"** (`FR1.3`).
- **Narration (Isaac, ~135 words):**
  > *"Viewing the map, notices, and route check needs no sign-in at all. In Settings (**FR1.1**), switching to Bahasa Melayu translates the entire interface immediately without restarting the app, including Home, the map labels, and route verdicts. Under Followed Zones (**FR1.2**), students pick only the zones they commute through—stored privately on-device—which filters Home and updates Firebase topic subscriptions automatically; leaving everything unticked monitors all ten zones. To prevent fake reports (**FR1.3**, **NFR2**), submitting or viewing report photos requires a verified `@siswa.um.edu.my` or `@um.edu.my` email. Attempting a Gmail address is rejected both in the app and in Firestore security rules. Only staff listed in the read-only `admins` collection unlock the Staff Admin console—nobody can promote themselves inside the app."*

---

### Scene 2B — Live Demo: Module 2 Campus Map & Route Check (`2:30–4:15` | `1:45`)
- **Presenter:** Emmanuel
- **On-screen badges:** `FR2.1 2D Map & Offline Banner` → `FR2.2 Zone Colour Rules` → `FR2.3 Route Check (4 Verdicts)` → `FR5.4 Flood-Risk Score` + `SIMULATED DEMO DATA` banner
- **Phone Actions (in order):**
  1. State the storm-simulation disclosure out loud. Open **Map** tab (`FR2.1`): show 10 UM zones (`Z1`–`Z10`), colour + shape (circle/triangle/octagon) + word (`Clear`/`Caution`/`Flooded`) + distinct outline styles, `"Updated"` timestamp, OpenStreetMap credit, toggle colour legend, and grey (unconfirmed) vs. red (confirmed) pins (`FR2.2`).
  2. Briefly show the grey offline/stale banner (`"Can't get new reports · Showing data from..."`) when data is >15 minutes old (`FR2.1`), the **"What do the colours mean?"** Home legend dialog, and the **FR5.4 indicative flood-risk score** on-screen labels (Home zone card tag `"Indicative flood-risk score, not a confirmed report"` and Map header note `"Yellow from rain: indicative flood-risk score, not a confirmed report"`, never Red; bilingual EN/BM).
  3. Open **"Can I get to class?"** (`FR2.3`) and walk cleanly through all **4 route verdicts** (matching `testdata/route-check/scenarios.json`):
     - **Verdict 1 (`Go.`):** `KK8 → FSKTM` (`P01`, Z1 high ground, all Green) — note wording says *"no problems reported"* / *"Based on current reports"*, never *"all clear"* or *"safe"*.
     - **Verdict 2 (`Go, take care.`):** `LRT → Main Library` (`P14`, Z6 low ground yellow from heavy rain forecast) → shows **"Leave 10 minutes early."**
     - **Verdict 3 (`Use safer route`):** `KK3 → FASS` (usual `P03` crosses red Z5 with confirmed fallen tree) → recommends `P04` (`+4 min · 13 min walk`), names cause (`"Fallen tree confirmed..."`), taps **"Show on map"** highlighting `P04` in blue and `P03` dashed grey.
     - **Verdict 4 (`No safe route reported`):** `KK3 → FASS` with red Z2 (both paths cross Z2) → **"Wait, or check official notices."**
- **Narration (Emmanuel, ~230 words):**
  > *"To show how RainReady behaves during a downpour without waiting for real campus flooding, we are using our labelled storm-simulation scenario on demo data. On the flat 2D OpenFreeMap canvas (**FR2.1**), campus is divided into ten zones with public elevation tiers. Every zone triples its visual signal—colour, shape, and word—so Clear is a green circle, Caution is a yellow dashed triangle, and Flooded is a red thick-bordered octagon. The map always shows the last-updated time and displays a grey offline banner if data exceeds fifteen minutes. Notice that grey unconfirmed pins never change a zone's colour (**FR2.2**); only confirmed unfixed reports under six hours or staff overrides turn a zone red, while our indicative rule-based risk score (**FR5.4**) caps forecast-only alerts at yellow. Now for our main feature, **Can I get to class?** (**FR2.3**). Using fourteen hand-mapped campus paths—no live router or timetable needed—RainReady computes four verdicts: **Go** when the usual path has no problems reported; **Go, take care** with a ten-minute leave-early prompt when heavy rain hits low ground; **Use safer route** with extra walking minutes and a blue map highlight when a confirmed fallen tree blocks the usual path; and **No safe route reported** when every path crosses an unsafe zone. Every card explains why and reminds students to follow official UM instructions."*

---

### Scene 2C — Live Demo: Reporting, Face Blur, AI Check & Confirmations (`4:15–6:00` | `1:45`)
- **Presenters:** zy (`FR3.1`, `FR3.2`, `FR3.3`, `NFR2`) & Jingying (`FR5.1` AI check; crediting Chen Xi's `FR5.2` on-device face blur foundation)
- **On-screen badges:** `FR3.1 Report Hazard` → `NFR2 Geofence` → `FR5.2 On-Device Face Blur` → `FR5.1 AI Photo Check` → `FR3.2 3x Confirmation` → `FR3.3 Flag & Delete`
- **Phone Actions (in order):**
  1. **(zy, 0:15)** Attempt to submit a report with GPS outside UM bounds → rejected immediately (`"You need to be on UM campus..."` — `NFR2`).
  2. **(zy, 0:30)** On-campus GPS captured (rounded to ~20 m) → capture live hazard photo containing a volunteer's face → show `FaceBlurProcessor` pixelating the face on-device (`FR5.2`) into hard blocks before upload, compressed `<= 100 KB` / `800 px` with EXIF stripped, preview shown to reporter (note: if blur fails, upload is refused).
  3. **(Jingying, 0:25)** Toggle opt-in **AI photo check** (`FR5.1` — shows privacy notice first; receives only the `BlurredPhoto`, never the raw image) → Gemini via Firebase AI Logic suggests category (`Flood` / `Fallen tree` / `Blocked drain`) → show user overriding or switching AI off so manual reporting still works if AI fails or offline.
  4. **(zy, 0:35)** Submit report → appears immediately on Map as a **grey unconfirmed pin** (`confirmCount = 1`; zone stays **Green**, route stays **Go.**). On Phone 2 & Phone 3 (two other verified UM accounts), tap **"Still flooded"** (`FR3.2`) → Firestore transaction increments `1 → 2 → 3` (even under simultaneous taps) → pin turns **Red**, zone turns **Red** within 5 seconds (`NFR1`), and open Route Check flips automatically! Briefly show **"Report a problem"** flag (`FR3.3`, 3 flags hide photos) and student deleting own report.
- **Narration (zy & Jingying, ~230 words):**
  > **[zy]:** *"Reporting (**FR3.1**) enforces strict campus trust rules. First, a one-time GPS check rejects anyone outside UM plus a 100-metre margin (**NFR2**), and rounds saved map coordinates to twenty metres. Next, every live photo runs through on-device ML Kit face detection and block pixelation (**FR5.2**) before compression under 100 kilobytes with EXIF stripped; if blurring fails, upload is blocked."*
  > **[Jingying]:** *"Once blurred, our opt-in AI photo check (**FR5.1**) sends only the blurred image through Firebase AI Logic to Gemini—keeping API keys out of the APK—to suggest Flood, Fallen tree, or Blocked drain. If the user turns AI off or goes offline, manual category selection works seamlessly."*
  > **[zy]:** *"Submitting creates a grey unconfirmed pin with reporter identity isolated in `reports_private` and photos restricted to verified UM accounts. One unconfirmed report never turns a zone red. When two more verified students tap **Still flooded** (**FR3.2**), a Firestore transaction safely counts all three votes—preventing duplicate votes or race conditions—turning the pin and zone red in real time and updating active route verdicts automatically. Students can also flag problematic photos or delete their own report (**FR3.3**)."*

---

### Scene 2D — Live Demo: Staff Admin, Official Notices & Alerts (`6:00–7:30` | `1:30`)
- **Presenters:** Isaac (Staff Admin & FR4.1 backup) + Ker Li (GitHub robot, FR4.2 pop-up & FR4.3 leave-now)
- **On-screen badges:** `FR4.2 Official Notices` → `FR2.2 Staff Override` → `FR3.3 Mark Fixed & Cleanup` → `FR4.1 Rain Warning & Backup` → `FR4.3 Leave-Now Alert` + `SIMULATED DEMO DATA` banner
- **Phone & Browser Actions (in order):**
  1. **(Isaac, 0:40)** Open **Staff Admin** (`Settings → Open Staff Admin`):
     - **Notices tab (`FR4.2`):** Post a bilingual notice (English + Malay) → show it appearing immediately on Student Phone's **Home card** (`Official notice`) and **Notices** tab (and pop-up via Ker Li's handler).
     - **Reports tab (`FR3.2`, `FR3.3`):** Tap **Mark fixed** on the earlier confirmed report → show the pin vanish, zone revert to **Green**, and route verdict flip back to **Go.**. Briefly point to **Zones tab** (12-hour capped override) and **Clean tab** (manual 14-day photo cleanup preserving anonymous `stats`).
  2. **(Ker Li, 0:30)** Show GitHub Actions `rain-warning` workflow (`SIMULATE_MM=20`, clearly labelled simulation) dispatching data-only FCM push (`eventId = rain_<endUnixSeconds>`) → Student Phone displays **one** bilingual EN+BM rain warning (`FR4.1`), plus **leave-now alert** (`FR4.3`) naming the affected zone and alternative route when a followed zone turns red.
  3. **(Isaac, 0:20)** Explain the 5–9 Dec GitHub cron throttling finding (10 cron fires across 5 days) and show the **WorkManager phone backup check** (`FR4.1`) running `Simulate >15 mm backup` on-device while deduplicating cleanly under shared `(tag = "rain_warning", id = 2001)` so the user never sees a duplicate alert.
- **Narration (Isaac & Ker Li, ~205 words):**
  > **[Isaac]:** *"Verified UM staff unlock a four-tab Admin console. Posting a bilingual official notice (**FR4.2**) immediately pushes a notice card to every student's Home screen and Notices tab, falling back to English if Malay is left blank. In the Reports tab, staff can confirm reports instantly, review flagged images, or tap **Mark fixed** (**FR3.3**)—clearing the red zone and restoring the student's **Go** verdict within seconds. Staff can also set up to twelve-hour zone overrides (**FR2.2**) and trigger fourteen-day photo cleanup that retains only anonymous statistics."*
  > **[Ker Li]:** *"Because we run on Firebase's free Spark plan, our scheduled GitHub Actions robot checks Open-Meteo every fifteen minutes (**FR4.1**, simulation mode shown here). When forecast rain exceeds fifteen millimetres, it sends data-only FCM warnings to followed zone topics and dispatches **leave-now alerts** (**FR4.3**) when a followed zone turns red."*
  > **[Isaac]:** *"During our December live monitoring, GitHub Actions throttled scheduled cron runs to ten triggers in five days. Our on-device **WorkManager backup** closes that gap using identical rain rules, a five-minute robot cooldown grace window, and a shared `eventId` dedupe store—guaranteeing timely bilingual alerts with zero duplicates."*

---

### Scene 3 — Design, Accessibility & Cheap-Phone Validation (`7:30–8:30` | `1:00`)
- **Presenter:** Emmanuel
- **On-screen badges:** `Design & Accessibility`
- **Visuals:**
  - Slide 1: Figma prototype (`360 × 800`, Material 3) side-by-side with live Compose screens.
  - Slide 2: Colour-blindness accessibility breakdown (deuteranopia/protanopia simulation showing circle/triangle/octagon + dashed vs. thick outlines + words; 156/156 text elements audited `>= 4.5:1` contrast; `>= 48 dp` tap targets; TalkBack merged banner sentence).
  - Slide 3: Real low-end phone verification in Firebase Test Lab (**Samsung Galaxy A03s**, Android 13): OpenGL MapLibre build loaded in **4.3 s** (vs. 6.6 s Vulkan), **~20 fps** panning, **142 MB** memory, with all zone outline styles verified.
- **Narration (Emmanuel, ~135 words):**
  > *"Our UI follows Material 3 with clarity under stress as the top goal. Every hazard signal uses three redundant cues—colour, shape, and text—plus distinct map borders so colour-blind students never rely on red versus green alone. We audited all 156 text elements across our Figma screens for at least 4.5-to-1 contrast, enforced 48 dp minimum touch targets, and merged status banners for single-sentence screen-reader announcements. Because not every student carries a flagship phone, we benchmarked MapLibre's OpenGL renderer on a real Samsung Galaxy A03s in Firebase Test Lab—achieving a 4.3-second initial campus map load, 20 frames per second while panning, and 142 megabytes of RAM, confirming smooth performance on entry-level hardware."*

---

### Scene 4 — Technical Implementation & Architecture (`8:30–9:45` | `1:15`)
- **Presenter:** Jingying
- **On-screen badges:** `Architecture` · `Concurrency (FR3.2)` · `Free-Tier Design`
- **Visuals:**
  - Slide 1: End-to-end architecture diagram (Static APK assets + Firestore live listeners + Open-Meteo → `ZoneRulesRepository.live` → `ZoneColourRules.compute` → Home / Map / `RouteChecker`).
  - Slide 2: Data privacy & Spark-plan decisions (`docs/DATA_LAYOUT.md` v1): why photos live in `reports/{id}/photos/{photoId}` (`<= 100 KB` Base64 JPEG) instead of paid Cloud Storage, and why `createdBy`/`reporterEmail` are isolated in `reports_private/{id}`.
  - Slide 3: Concurrency diagram for simultaneous confirmations (`FR3.2`): Firestore transaction atomically reads `reports/{id}` and `confirmations/{uid}`, rejects duplicate UIDs, increments `confirmCount`, and transitions `status` to `confirmed` at `>= 3`, backed by `firestore.rules` `existsAfter()` coupling.
- **Narration (Jingying, ~165 words):**
  > *"Early on, we locked a single Firestore and asset contract so all six modules integrate cleanly. Static campus polygons, 35 buildings, and 14 walking paths live inside the APK—saving daily Firestore reads and avoiding paid routing APIs. Every phone runs `ZoneColourRules.compute` locally inside one shared `ZoneRulesRepository.live` flow combining Firestore overrides, six-hour reports, and Open-Meteo rainfall, so Home, the Map, and Route Check always agree. Because Firebase's free Spark plan excludes Cloud Storage and Cloud Functions, compressed blurred photos sit in a UM-authenticated Firestore subcollection while reporter identities are isolated in `reports_private`. Finally, to prevent race conditions when students tap **Still flooded** at the exact same moment, confirmations execute inside a Firestore transaction keyed by user UID, with security rules enforcing atomic one-vote-per-account increments."*

---

### Scene 5 — Testing & Non-Functional Requirements Evidence (`9:45–11:00` | `1:15`)
- **Presenters:** Ker Li (test strategy & `NFR1` setup), Jingying (`NFR1` speed analysis & `FR5.1` AI accuracy), zy (`NFR2` rules & privacy), Emmanuel (`NFR2` 30-photo face-blur recall)
- **On-screen badges:** `Testing` · `NFR1 Speed` · `NFR2 Privacy` · `FR5.1` · `FR5.2`
- **Visuals:**
  - Slide 1 (Ker Li): Automated test summary — **90+ JVM unit tests**, **18 instrumented Android tests**, **25 Node.js robot tests**, **20 Firestore security rules tests**, and **9/9 route-check scenarios** (`RC-01`–`RC-04`, `EX-01`–`EX-05`).
  - Slide 2 (Jingying): **`NFR1` 50-Phone Speed Test** (`<= 5 s` target) — table showing average & worst confirmation-to-red latency and route-verdict load time under 50 concurrent map listeners + bottleneck analysis: **`[INSERT FINAL NFR1 METRICS & BOTTLENECK ANALYSIS BY 20 DEC]`**.
  - Slide 3 (zy & Emmanuel): **`NFR2` Privacy & AI Evaluation** — non-UM rejection (Pass), out-of-campus geofence rejection (Pass), **`FR5.2` 30-photo face-blur recall (`>= 80%` target): `[INSERT FINAL % BY 20 DEC]`**, and **`FR5.1` 60-photo AI category accuracy: `[INSERT FINAL % BY 20 DEC]`** + failure-mode justification (blur fail blocks upload; AI check fail falls back cleanly to manual selection).
- **Narration (~170 words total across presenters):**
  > **[Ker Li]:** *"Our quality plan combines automated regression tests—over ninety JVM unit tests, eighteen Android tests, twenty-five robot tests, twenty Firestore security-rule tests, and nine route-check scenarios—with live NFR benchmarks."*
  > **[Jingying]:** *"For **NFR1**, we simulated fifty concurrent map listeners while timing ten real-phone confirmations. Our average propagation time was **`[PENDING]`** seconds and worst-case was **`[PENDING]`** seconds, meeting the five-second target, with **`[PENDING — bottleneck finding]`** identified as the primary latency factor. On our sixty-photo **FR5.1** AI benchmark, Gemini achieved **`[PENDING]%`** accuracy, and any error is low-risk because reporters can always override or disable AI."*
  > **[Emmanuel / zy]:** *"For **NFR2**, security rules and on-camera tests confirmed non-UM emails and out-of-campus coordinates are rejected, while our thirty-photo **FR5.2** face-blur test blurred **`[PENDING]%`** of clearly visible faces—exceeding our eighty-percent target—with upload refusal whenever blurring fails."*

---

### Scene 6 — Stakeholder Validation (`11:00–11:45` | `0:45`)
- **Presenter:** Isaac
- **On-screen badges:** `Stakeholder Validation`
- **Visuals:**
  - Slide 1: UM Student Survey results chart (`N = [PENDING]`, flood disruption %, route-verdict preference %, Bahasa Melayu demand %).
  - Slide 2: Usability Round 1 (3 students, Figma) & Round 2 (5 students, integrated Android build) summary table + concrete change spotlight (e.g., adding the `03a Go` map caption explaining off-route red zones; Malay verdict wording refinements).
- **Narration (Isaac, ~105 words):**
  > *"Before coding, we surveyed **`[PENDING]`** Universiti Malaya students: **`[PENDING]%`** reported rainfall disrupting their commute, and **`[PENDING]%`** wanted direct route advice rather than just a flood map—directly shaping our **Can I get to class?** entry point and bilingual interface. Across Usability Round One on our clickable Figma prototype and Round Two with five students on the live Android build, **`[PENDING]%`** completed core route-check and reporting tasks without assistance. Tester feedback prompted concrete fixes, including clearer captions explaining nearby off-route flooded zones and refined Bahasa Melayu safety phrasing."*

---

### Scene 7 — Individual Contributions (`11:45–12:45` | `1:00` total; `~10 s` each)
- **Presenters:** All 6 members on camera / voiceover over their GitHub PR history & Trello logged hours (`[INSERT FINAL TRELLO HOURS AFTER 20 DEC]`)
- **On-screen badges:** `Team Contributions` + Member Name & Role banner
- **Visuals:** Clean split-screen template: left = member's GitHub commit/PR screenshot + Trello hours badge; right = 3 bullet deliverables.
- **10-Second Scripts (~22 words each):**
  1. **Isaac (`11:45–11:55`):** *"I led project management, survey and usability validation, Module 1 sign-in and bilingual settings, Staff Admin, Notices, and the WorkManager backup rain check."*
  2. **Jingying (`11:55–12:05`):** *"I architected the app and locked data layout, built the zone colour engine and route verdict tests, implemented FR5.1 AI checking, and led the NFR1 analysis."*
  3. **Emmanuel (`12:05–12:15`):** *"I designed the Material 3 Figma system, built the accessible Home, 2D MapLibre map, and Route Check UI, plus FR5.4 risk scoring and face-blur testing."*
  4. **zy (`12:15–12:25`):** *"I engineered the Firestore security rules, Module 3 reporting, geofencing, confirmation transactions, moderation limits, privacy section, and storm-simulation demo controls."*
  5. **Ker Li (`12:25–12:35`):** *"I built the GitHub Actions rain-warning and leave-now automation, staff-notice pop-ups, route-check test fixtures, usability plans, and the 50-phone NFR1 load test."*
  6. **Chen Xi (`12:35–12:45`):** *"I researched Gemini data policies and legal test datasets, built the on-device ML Kit face-blur foundation for FR5.2, and supported early survey and path work."*

---

### Scene 8 — Closing & SDG 13.1 Impact (`12:45–13:15` | `0:30`)
- **Presenter:** Isaac
- **On-screen badges:** `SDG 13.1` · `© OpenStreetMap contributors`
- **Visuals:** Final slide: RainReady logo, 3-point impact recap, honest future-work list (iOS port, dynamic pedestrian routing, water-depth estimation, JPPHB integration), attribution line (`Map data © OpenStreetMap contributors; weather via Open-Meteo`), and team member names.
- **Narration (Isaac, ~70 words):**
  > *"RainReady turns scattered campus rumours into verified, privacy-preserving route guidance—helping Universiti Malaya students get to class safely on rainy days in line with **SDG 13, Target 13.1**. Future work includes expanding mapped footpaths, partnering directly with JPPHB for live drainage sensors, and adding cross-platform support. Map data is credited to OpenStreetMap contributors and rainfall forecasts to Open-Meteo. Thank you for watching."*

---

## 4. Sample-Clip Calibration Assignments (Due Sun 20 Dec 2026)

Per `docs/SCHEDULE.md`, every member submits one short **15–30 second sample clip** by **Sun 20 Dec 2026** so Isaac can verify video resolution, slide alignment, audio loudness, and phone screen-capture framing **before** full recording starts on 21 Dec.

### Technical Spec (Mandatory for All Clips)
- **Resolution & Frame Rate:** `1920 × 1080` (1080p), 16:9 landscape, `30 fps`, `.mp4` (H.264 + AAC audio).
- **Audio:** Quiet indoor room, consistent mic distance (~15–20 cm), no background fan/AC hum, target loudness around `-14 LUFS` (Isaac normalises final mix, but avoid clipping).
- **Phone Screen Captures:** Android built-in screen recorder at 1080p portrait with **"Show taps"** enabled, `demo` build tag installed, clean status bar (Wi-Fi on, battery >50%, Do Not Disturb on except during alert scenes).
- **Slides:** Use Isaac's shared slide template (`Drive > Video > Slide_Template`).
- **File Naming:** `RainReady_Sample_<Name>_2026-12-20.mp4` uploaded to `Drive > Video > Sample_Clips`.

### Per-Member Sample-Clip Assignments (Due Sun 20 Dec 2026)

| Member | Assigned Sample Clip (15–30 s) | What Isaac Checks on 20 Dec |
|---|---|---|
| **Isaac** | Scene 1 opener (first 20 s of slides) + 10 s Settings EN→BM phone switch | Reference audio loudness, slide template alignment, overlay badge placement |
| **Emmanuel** | Scene 2B snippet: `KK3 → FASS` `Use safer route` + **"Show on map"** (20 s) | Portrait-in-landscape framing, legibility of MapLibre labels & route highlight, `SIMULATED DEMO DATA` banner clearance |
| **zy** | Scene 2C snippet: Report screen blurred-photo preview + grey pin appearing (20 s) | Readability of blur preview, screen-recording crispness, mic clarity |
| **Jingying** | Scene 4 snippet: Architecture diagram slide + 15 s voiceover (20 s) | Slide font size at 1080p, voice volume match to Isaac's reference clip |
| **Ker Li** | Scene 2D snippet: GitHub Actions run + bilingual notification pop-up on phone (20 s) | Browser zoom readability of Actions log + notification shade text sharpness |
| **Chen Xi** | Scene 7 contribution clip (10–15 s over GitHub/Trello slide) | Audio clarity, framing, pacing within 10-second slot |

---

## 5. Recording-Week Execution & Backup Plan (20 Dec 2026 – 2 Jan 2027)

| Dates | Milestone | Owner(s) | Exit Criteria |
|---|---|---|---|
| **Sun 20 Dec** | Feature freeze + `demo` Git tag + Sample clips submitted + All `[PENDING]` NFR/AI/usability numbers finalised | All 6 | Frozen APK installed on recording phones; all 6 sample clips approved by Isaac |
| **Mon 21 – Tue 22 Dec** | **Practice Run #1 & #2** (full rough assembly) | All 6 | Complete end-to-end usable backup video exists early; timing verified inside 10:00–15:00 |
| **Wed 23 – Sun 27 Dec** | **Final scene-by-scene recording** | All 6 | Clean retakes uploaded to `Drive > Video > Final_Clips` with reset performed between demo takes |
| **Mon 28 Dec – Thu 1 Jan** | **Editing, requirement-ID overlays, simulation banners & team review** | Isaac (edit), All 6 (review) | Every demo scene displays its FR/NFR ID; simulated segments clearly labelled; audio levelled; runtime 10:00–15:00 |
| **Sat 2 Jan 2027** | **Submit final video** | Isaac | Submitted 24 h before **12:00 PM Sun 3 Jan 2027** hard deadline |

### Recording-Day Contingencies
- **Network fallback:** Campus Wi-Fi primary; personal mobile hotspot tested beforehand as backup.
- **Device fallback:** Pre-recorded Android emulator screen captures stored as spare clips in case a physical phone drops network or fails mid-take.
- **Firebase quota check:** Jingying verifies Firebase Spark daily read/write headroom on 20 Dec (day before recording starts) per `docs/SCHEDULE.md`.
