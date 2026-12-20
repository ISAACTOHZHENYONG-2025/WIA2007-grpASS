'use strict';
// Leave-now decision (FR4.3) for the GitHub robot. No Firebase or network code here.
//
// Team design (Jingying, 11 Dec 2026):
//  - Trigger: a zone turns red (zone-rules.js, same rule as the app). Rain is NOT a leave-now trigger.
//  - State-based, one record per zone in zoneRedAlerts/{zoneId} (DATA_LAYOUT 3.11):
//      red and not yet alerted -> send, and only after a successful send set isRedAlerted = true
//      not red                 -> set isRedAlerted = false (so red -> fixed -> red alerts again)
//  - Topic: that zone's rain_zN topic, data.type = "leave_now", zoneId, eventId.
//  - Separate from the rain warning: never reads or writes the rain cooldown collection.
//  - Limitation: a red -> not red -> red change inside one gap between runs is not seen.

const { isRed, zoneState } = require('./zone-rules');
const { ZONES, topicForZone } = require('./rain-logic');

// eventId for one red period: red_<zoneId>_<seconds when the red cause started> (PR #39 review, point b).
// The same red period always gives the same ID, so a retry after a failed state write can be
// de-duplicated on the phone. Falls back to the run time only if the start is unknown.
function redEventId(zoneId, sinceMs, nowMs) {
  const t = Number.isFinite(sinceMs) ? sinceMs : nowMs;
  return `red_${zoneId}_${Math.floor(t / 1000)}`;
}

function buildLeaveNowMessage(topic, zoneId, eventId) {
  return {
    topic,
    data: { type: 'leave_now', zoneId: String(zoneId), eventId: String(eventId) },
    android: { priority: 'high' },
  };
}

// deps:
//   nowMs, log
//   zones: { [zoneId]: { staffOverride, staffOverrideUntilMs, reports: [...] } }  (all zones)
//   getAlertState(zoneId) -> { isRedAlerted, redEventId } or null       (may throw)
//   sendToTopic(message)  -> resolves on FCM success                     (may throw)
//   markAlerted(zoneId, eventId) -> isRedAlerted true + redEventId + lastLeaveNowSentAt + updatedAt
//   markCleared(zoneId)          -> isRedAlerted false + updatedAt
//   dryRun (optional): decide and log only
//   testTopic (optional): send each new red-zone message to this topic instead, no state read or write
async function runLeaveNow(deps) {
  const { nowMs, log, zones, getAlertState, sendToTopic, markAlerted, markCleared } = deps;
  const result = { status: '', sent: [], alreadyAlerted: [], cleared: [], failed: [] };

  for (const zoneId of deps.zoneIds || ZONES) {
    const zone = zones[zoneId] || { zoneId, reports: [] };
    const red = isRed(zone, nowMs);
    const why = zoneState(zone, nowMs);

    if (deps.testTopic) {
      if (!red) continue;
      const eventId = redEventId(zoneId, why.sinceMs, nowMs);
      if (deps.dryRun) {
        log(`${zoneId}: red (${why.reason}). DRY RUN: would send leave_now ${eventId} to test topic ${deps.testTopic}.`);
        continue;
      }
      try {
        await sendToTopic(buildLeaveNowMessage(deps.testTopic, zoneId, eventId));
        result.sent.push(deps.testTopic);
        log(`${zoneId}: red. TEST MODE: sent leave_now ${eventId} to ${deps.testTopic}. State not read or written.`);
      } catch (e) {
        result.failed.push({ zone: zoneId, reason: 'send failed' });
        log(`${zoneId}: TEST MODE send failed (${e.message}).`);
      }
      continue;
    }

    let state;
    try {
      state = await getAlertState(zoneId);
    } catch (e) {
      log(`${zoneId}: could not read zoneRedAlerts (${e.message}). Skipped this run.`);
      result.failed.push({ zone: zoneId, reason: 'state read failed' });
      continue;
    }
    const alerted = !!(state && state.isRedAlerted);

    if (!red) {
      if (alerted) {
        if (deps.dryRun) {
          log(`${zoneId}: no longer red. DRY RUN: would clear isRedAlerted.`);
          continue;
        }
        try {
          await markCleared(zoneId);
          result.cleared.push(zoneId);
          log(`${zoneId}: no longer red, isRedAlerted cleared.`);
        } catch (e) {
          result.failed.push({ zone: zoneId, reason: 'clear failed' });
          log(`${zoneId}: could not clear isRedAlerted (${e.message}).`);
        }
      }
      continue;
    }

    if (alerted) {
      result.alreadyAlerted.push(zoneId);
      log(`${zoneId}: still red, already alerted (${state.redEventId || 'no id'}). Not sent again.`);
      continue;
    }

    const eventId = redEventId(zoneId, why.sinceMs, nowMs);
    const topic = topicForZone(zoneId);
    if (deps.dryRun) {
      log(`${zoneId}: newly red (${why.reason}). DRY RUN: would send leave_now ${eventId} to ${topic}.`);
      result.sent.push(topic);
      continue;
    }
    try {
      await sendToTopic(buildLeaveNowMessage(topic, zoneId, eventId));
    } catch (e) {
      log(`${zoneId}: FCM send failed (${e.message}). isRedAlerted NOT set, will retry next run.`);
      result.failed.push({ zone: zoneId, reason: 'send failed' });
      continue;
    }
    try {
      await markAlerted(zoneId, eventId);
      result.sent.push(topic);
      log(`${zoneId}: newly red (${why.reason}). Sent leave_now ${eventId} to ${topic}, isRedAlerted set.`);
    } catch (e) {
      log(`${zoneId}: sent, but could not set isRedAlerted (${e.message}). May be sent again next run.`);
      result.failed.push({ zone: zoneId, reason: 'sent but state not recorded' });
    }
  }

  if (deps.dryRun) result.status = 'dry_run';
  else if (result.failed.length) result.status = 'partial_failure';
  else if (result.sent.length) result.status = 'alerted';
  else result.status = 'no_new_red';
  return result;
}

// Reports with these ID prefixes are test or demo data and never trigger a leave-now push:
// LOADTEST_ = NFR1 load test (tools/nfr1-load-test), DEMO_STORM_ = seeded demo storm
// (tools/demo-reset --seed-storm). Users could pick such an ID themselves; accepted for now.
const IGNORED_REPORT_PREFIXES = Object.freeze(['LOADTEST_', 'DEMO_STORM_']);

function isIgnoredReportId(reportId) {
  return typeof reportId === 'string' && IGNORED_REPORT_PREFIXES.some((p) => reportId.startsWith(p));
}

module.exports = { redEventId, buildLeaveNowMessage, runLeaveNow, IGNORED_REPORT_PREFIXES, isIgnoredReportId };
