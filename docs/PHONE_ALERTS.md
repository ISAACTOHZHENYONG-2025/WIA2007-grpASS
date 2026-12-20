# Phone alerts: what the app shows (FR4.2, FR4.3)

Owner: Ker Li. Robot side: `docs/RAIN_WARNING.md`. Rain warnings on the phone (FR4.1): Isaac's `RainReadyMessagingService` and `RainWarningBackupWorker`.

## FR4.2 Staff-notice pop-up (option A)

Decided by Isaac on 17 Dec 2026, for the 20 Dec freeze.

- While the app is open, the app watches the newest notice in `notices`. A **new** notice is shown **once** as a pop-up ("Official notice", with "OK" and "View all"). "View all" opens the Notices tab.
- "New" means: the notice has a server `createdAt` and is less than 24 hours old, its text is not blank, and this phone has not shown it before. The phone remembers shown notice IDs for 7 days (`seen_staff_notices` in the `rainready_alerts` preferences).
- The text follows the app language: Malay if it is set and the notice has Malay text, otherwise English (same rule as the Home card).
- Limitation: there is **no push** for notices. Nothing sends a `staff_notice` message (Spark plan, no Cloud Functions, and the robot does not watch notices), so a phone with the app closed sees the notice on the Home card and Notices tab the next time it opens. The receiver ignores a `staff_notice` push safely. A robot push (option B) can be added later if there is time.
- Code: `alerts/StaffNoticePopup.kt`, `ui/StaffNoticeDialog.kt`, wired in `ui/RainReadyApp.kt`. Tests: `StaffNoticePopupTest` (SN-01 to SN-07).

## FR4.3 Leave-now notification

Merged in PR #44 (17 Dec 2026). The robot sends it (PR #39).

- Payload `type = leave_now`, `zoneId`, `eventId = red_<zoneId>_<unixSeconds>`. Bad or mismatched payloads are ignored.
- Shown only for followed zones (no zones saved = all), on its own channel "Leave-now alerts", tag `leave_now_<zoneId>`, ID 3001. The same `eventId` is shown once.
- Text (EN + BM): "Leave now: <zone>. <zone> is now marked red. Leave now and avoid routes through it. Tap to check your route."
- **Tapping opens the general route check**, not a check already set for that zone. The user then picks a building, and the verdict avoids the red zone. (Point raised by Emmanuel on PR #39.)
- Real push test: Actions run 50020742337 (17 Dec), robot to emulator, tap opened the route check.
- Code: `alerts/LeaveNowLogic.kt`, `LeaveNowNotifier.kt`, `LeaveNowDedupeStore.kt`. Tests: `LeaveNowLogicTest` (PN-01 to PN-11).
