# RainReady

RainReady is an Android app for Universiti Malaya (UM) students and staff. It combines live flood reports, rain forecasts, and walking route checks in one campus view to answer whether you can get to class safely.

- Course: WIA2007 Mobile Application Development group project (2026/2027 Semester 1).
- SDG: Goal 13 (Climate Action), target 13.1 (strengthen resilience and adaptive capacity to climate-related hazards).
- Status: Feature-complete on `main` and frozen for demo recording and the final report.

## The problem

Heavy rain on the UM campus floods roads and car parks and brings down trees. Students usually find out by walking into it or from scattered WhatsApp messages. There is no single trusted place that shows which parts of campus are affected right now, or which way to walk to class.

## The idea in one sentence

Someone sees water, reports it with a photo, other students confirm it, the map turns red, everyone is warned, and the route check shows a safer way to class.

## What the app does

| Module | What it gives you |
|---|---|
| 1. Settings and access | English or Malay interface, zone subscriptions, UM-email sign-in to report, and staff admin tools |
| 2. Flood map and route check | 2D campus map with green, yellow, and red zones, report pins, and a route check that picks a building and returns Go, Go (take care), Use safer route, or No safe route reported |
| 3. Reporting | Live photo and location reports, peer confirmations, and staff resolution controls |
| 4. Alerts | Rain warnings, official staff notices, and leave-now alerts |
| 5. AI and risk | On-device ML Kit face blur, Gemini photo category check, and an indicative flood risk score |

See [docs/FEATURES.md](docs/FEATURES.md) for the full list of functional and non-functional requirements.

Anyone can view the map, receive alerts, and use the route check without signing in. Only reporting or confirming requires a verified UM email.

## Tech

- The Android app uses Kotlin, Jetpack Compose, and Material 3 in Android Studio.
- Authentication, database storage, and push notifications run on Firebase Authentication (UM email), Cloud Firestore, and Firebase Cloud Messaging on the free Spark plan, without Cloud Functions.
- The 2D map uses MapLibre with OpenStreetMap data. Local JSON and GeoJSON files in `app/src/main/assets/` store UM zones, buildings, and walking paths.
- Hourly rain forecasts come from Open-Meteo (free, no API key required).
- Photo category checks call Google Gemini through Firebase AI Logic with App Check. On-device Google ML Kit Face Detection blurs faces before upload.
- Scheduled GitHub Actions in `robot/` run every 15 minutes for rain warnings and leave-now alerts, and once daily to delete expired report photos after 14 days.

Map data is (c) OpenStreetMap contributors.

## Team

| Member | Role |
|---|---|
| Isaac (leader) | Project manager and developer (Module 1, admin page) |
| Jingying | Software architect and backend developer |
| Emmanuel Heng | UI/UX lead and map developer |
| zy | Reporting and database developer |
| Chen Xi | AI and risk developer |
| Ker Li | QA lead and alerts developer |

See [docs/ROLES.md](docs/ROLES.md) for responsibilities, hour logs, and buddy pairs.

## Documents

- [docs/TEAM_BRIEFING.md](docs/TEAM_BRIEFING.md) covers the project idea, team roles, weekly plan, research topics, and tools.
- [docs/FEATURES.md](docs/FEATURES.md) lists all five modules, every functional requirement, and both non-functional requirements.
- [docs/ROLES.md](docs/ROLES.md) maps who builds each feature and who writes each report section.
- [docs/SCHEDULE.md](docs/SCHEDULE.md) tracks the weekly timeline up to the 3 Jan video deadline and 10 Jan report deadline.
- [docs/AI_USAGE_LOG.md](docs/AI_USAGE_LOG.md) logs every use of an AI tool on the day it happened.

## What is in this repo

| Folder | What is in it |
|---|---|
| `app/` | Android app source (`src/main`), JVM unit tests (`src/test`), instrumented tests (`src/androidTest`), and UM campus GeoJSON and JSON assets (`src/main/assets/`) |
| `robot/` and `.github/workflows/` | Scheduled Node.js jobs for rain warnings, leave-now alerts, and 14-day photo cleanup, along with their unit tests |
| `firebase/` and root `firestore.*` | Firestore security rules, composite indexes, and emulator rules tests in `firebase/rules-tests/` |
| `docs/` | Project specs, data layout, schedule, demo script, testing notes, report drafts, and the AI Usage Log |
| `tools/` | Demo database reset script (`demo-reset/`) and the NFR1 50-device load test (`nfr1-load-test/`) |
| `testdata/` | Route-check scenario fixtures and the Firestore seeder (`route-check/`) |
| `ai-tests/` | AI accuracy and privacy evaluation results, such as the 30-photo face-blur test (no raw personal photos stored) |
| `experiments/` | Early Week 1 MapLibre and OpenFreeMap hardware benchmark prototype (`map-check/`) |

### Android app package layout (`app/src/main/java/my/edu/um/rainready/`)

| Package | Responsibility |
|---|---|
| `ui/` (`components/`, `map/`, `theme/`) | Jetpack Compose screens, dialogs, MapLibre view, and Material 3 theme |
| `data/` | Firestore repositories, campus asset loader, route checker, and demo storm scenario |
| `model/` | Domain models (`Zone`, `Campus`, `RouteVerdict`), safety guidelines, and localized strings |
| `alerts/` | FCM messaging service, WorkManager rain-warning backup, leave-now logic, staff notice popup, and topic sync |
| `ai/` | Gemini photo category check (`AiCategoryChecker`) and App Check setup |
| `faceblur/` | On-device ML Kit face detection and blur processor |
| `zone/` and `risk/` | Zone colour rules (`GREEN`, `AMBER`, `RED`) and indicative flood risk scoring |

## Build and test

```bash
# Android unit tests and debug APK (on Windows, use .\gradlew.bat)
./gradlew :app:testDebugUnitTest :app:assembleDebug

# Robot (Node.js) unit tests
node --test robot/rain-logic.test.js robot/leave-now.test.js robot/photo-cleanup-logic.test.js
```

## How we work

- `main` stays working at all times, and nobody pushes straight to it.
- Each task goes on its own small branch (such as `zy/report-flow`) and merges by pull request after one teammate reviews it.
- Commit small and often under your own GitHub account.
- Never commit secrets (AI keys, Firebase service keys, or robot keys). Store them in GitHub repository secrets instead.
- Track tasks on the Trello board "rainready" (invite link in the team group chat). Each card lists the owner, requirement ID, and hours logged in comments.
- Keep test photos, survey sheets, report drafts, and video clips in the [shared Google Drive folder](https://drive.google.com/drive/folders/1YjoNVD43q-0-KFF2gkpKoKAVgnb-UtDM?usp=drive_link).
- Hold a weekly 15-minute check-in.

## Deadlines

- Video (10 to 15 minutes) is due 12pm Sun 3 Jan 2027. Target submission is Sat 2 Jan.
- Report is due 12pm Sun 10 Jan 2027. Target submission is Sat 9 Jan.
