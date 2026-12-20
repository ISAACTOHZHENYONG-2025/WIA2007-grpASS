# Rain warning job (GitHub Actions)

Owner: Ker Li. Files: `.github/workflows/rain-warning.yml`, `robot/rain-logic.js`, `robot/rain-warning.js`, `robot/rain-logic.test.js`.

## Agreed rules
Decided by Isaac: team plan section 6.2A "Rain-warning decisions (19 Nov 2026)" https://docs.google.com/document/d/19hqdpRRAfHQJw9O91C5fkT34Pw4ly6BHhCg_7B3ssis/edit?pli=1&tab=t.0#heading=h.ys47xm3loec4 and section 4 "Weather" (UM coordinate, 20 Nov). The overlapping-hours window and the warning wording were decided by Isaac in the team group chat on 20 Nov 2026.

- Source: Open-Meteo hourly `precipitation` (mm). Each value is the sum of the **preceding** hour (the 15:00 value covers 14:00-15:00).
- Location: one campus point, lat 3.1231, lon 101.6529 (UM map centre), reused for all zones.
- Trigger: warn if **either** hourly interval overlapping the next 60 minutes is **strictly above 15 mm**. 15.0 does not trigger. At an exact hour, the interval that just ended is excluded.
- Topics: `rain_z1` to `rain_z10`.
- Wording: "Heavy rain forecast around UM soon. Check conditions before travelling."
- Schedule: every 15 minutes. GitHub may start scheduled runs late, and only runs them from `main`.
- Cooldown: 60 minutes per zone, stored in `zoneWarningCooldowns/{zoneId}.lastWarningSentAt`, written only after FCM accepts the send. Phones have read-only access (zy's rules), for Isaac's WorkManager backup check. Layout: `docs/DATA_LAYOUT.md` section 3.10.
- Only one run at a time (workflow `concurrency` group `rain-warning`, `cancel-in-progress: false`).

## Dedupe with the phone backup (team design, led by Jingying, 24 Nov 2026)
- `eventId` = `rain_<endUnixSeconds>`: end time (unix seconds, UTC) of the **earliest** hourly interval in the next 60 minutes with mm > 15. Campus-wide, no zone in it. Same rain hour gives the same ID on the robot and the phone.
- The robot sends a **data-only** FCM message (no `notification` block), `android.priority: high`. The app posts the notification itself with tag `rain_warning` and ID `2001`, so a robot warning and a phone-backup warning replace each other instead of showing twice.
- Sample payload (topic `rain_z6`, interval ending 20 Nov 15:00 MYT):
```json
{
  "topic": "rain_z6",
  "data": {
    "type": "rain_warning",
    "eventId": "rain_1795158000",
    "zoneId": "Z6",
    "title": "RainReady",
    "body": "Heavy rain forecast around UM soon. Check conditions before travelling."
  },
  "android": { "priority": "high" }
}
```
- Tests: EV-01 to EV-07 in `robot/rain-logic.test.js`.
- **Needs the app:** a data-only message shows nothing until the app handles it (Isaac's app change). The current skeleton app does not, so phone checks of the robot wait for that change. If the app is force-stopped, Android may not deliver data messages.

## Operations
- Secret: uses the repository secret `FIREBASE_SERVICE_ACCOUNT` (already used by `test-push`).
- Who watches live runs: Isaac and Jingying (agreed in the PR #14 review). GitHub emails failed scheduled runs to the person who last changed the cron schedule in the workflow file.
- Failed runs (red): forecast source down, missing forecast, or a zone that could not be sent or recorded.

## Known limitations (not blocking, from PR #14 review)
a. **All 10 zone topics fire together.** A user following several zones gets one message per zone, but they share one `eventId` and the app shows them under the same tag + ID, so only one notification stays visible (see Dedupe above).
b. **Effective cooldown is 60-75 minutes, not exactly 60.** The timestamp is written after the send, and the job only runs every 15 minutes, so the first run after the 60 minutes are up can be up to 15 minutes later (more if GitHub starts the run late).
c. `firebase-admin` is pinned to **14.5.1** in the workflow. Update it on purpose, not automatically.
d. Phone backup (Isaac's WorkManager) and leave-now alerts are separate and not handled by this job.
e. **GitHub Actions schedule throttling (observed 5–9 Dec 2026).** In Ker Li's live-run test log on `main` (`Drive > Testing > KerLi_rain-warning-test-results`), all 13/13 executed runs succeeded (including manual test pushes to `test` and `rain_z6`), but GitHub only fired the 15-minute cron schedule 10 times across 5–9 Dec 2026. Because robot-only rain warnings can arrive hours late, the on-device WorkManager backup check (FR4.1) is required for timely alerts.

## Leave-now alerts (FR4.3)
Added 11 Dec 2026 (Ker Li). Design by Jingying (11 Dec 2026). Isaac confirmed the heavy-rain and topic choices (points 1 and 3) and the receiver stub on 12 Dec 2026 (PR #39).

- **Trigger:** a zone **turns red**, using the same rule as the app (`ZoneColourRules.kt`): an active staff override wins (≤ 12 h); else a confirmed, unfixed report younger than 6 h (exactly 6 h = stale). Port: `robot/zone-rules.js`, parity tests P-01 to P-10 in `robot/leave-now.test.js` (same cases as `ZoneColourRulesTest.kt`).
- **Heavy rain is not a leave-now trigger.** It is the same event as the FR4.1 rain warning above, so no second push is sent for it.
- **No repeats:** state per zone in `zoneRedAlerts/{zoneId}` (`docs/DATA_LAYOUT.md` 3.11). Newly red and not yet alerted → send, then set `isRedAlerted = true` only after FCM accepts it. Not red → `isRedAlerted = false`. So red → fixed → red is a new alert.
- **Separate from the rain cooldown:** the leave-now step never reads or writes `zoneWarningCooldowns` (test LN-07).
- **Message:** data-only, to **that zone's topic only** (`rain_zN`): `type: "leave_now"`, `zoneId`, `eventId = red_<zoneId>_<unixSeconds>` (seconds when the red period started, so a retry keeps the same ID), `android.priority: high`. The app shows it with its own tag (`leave_now_<zoneId>`), so it never replaces the rain warning (tag `rain_warning`).
- **Workflow:** step "Check red zones and send leave-now alerts" in `rain-warning.yml`, after the rain step. It still runs if the rain step failed (red zones do not need the forecast), but not if the tests or install failed. Manual test input `simulate_red_zone` (only with `dry_run` or `test_topic`). Note: `test_topic` applies to both steps in a manual run.
- **App today:** the receiver (PR #31) only logs `leave_now` messages until the FR4.3 phone handler is added, so they are never shown as a rain warning.
- **Ignores load-test and demo reports:** IDs starting `LOADTEST_` (NFR1 load test) or `DEMO_STORM_` (`tools/demo-reset --seed-storm`) are skipped, so seeding the demo storm never sends real leave-now pushes (users could choose such an ID; acceptable for now).
- **Limitations:** a red → not red → red change between two runs is missed; GitHub may run the schedule much less often than every 15 min (see above), so a leave-now alert can be late.

