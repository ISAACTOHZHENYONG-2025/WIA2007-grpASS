'use strict';
// Red-zone rule for the GitHub robot: a line-by-line port of the red part of the app's
// app/src/main/java/my/edu/um/rainready/zone/ZoneColourRules.kt (Jingying), so the robot and
// the phone agree on when a zone is red (leave-now, FR4.3).
//
//  1. An active staff override wins: its colour is used while now < staffOverrideUntil and the
//     end is at most 12 h away (a longer one is treated as a bad value and ignored).
//  2. Otherwise the zone is red if it has a report with status "confirmed" (any case), no fixedAt,
//     a createdAt, and is younger than 6 h (exactly 6 h = stale).
//  3. Unconfirmed reports never make a zone red.
// Rain is not part of leave-now: heavy rain is the FR4.1 rain warning (rain-logic.js), and the
// team agreed not to send a second push for it (Jingying, 11 Dec 2026).

const HOUR_MS = 60 * 60 * 1000;
const STALE_REPORT_MS = 6 * HOUR_MS;
const MAX_OVERRIDE_MS = 12 * HOUR_MS;

function parseColour(s) {
  const v = typeof s === 'string' ? s.trim().toLowerCase() : '';
  return v === 'green' || v === 'yellow' || v === 'red' ? v : null;
}

function isActiveConfirmedReport(r, nowMs) {
  return (
    typeof r.status === 'string' &&
    r.status.toLowerCase() === 'confirmed' &&
    r.fixedAtMs == null &&
    r.createdAtMs != null &&
    nowMs - r.createdAtMs < STALE_REPORT_MS
  );
}

// zone = { zoneId, staffOverride, staffOverrideUntilMs, overrideSetAtMs, reports: [{ status, category, createdAtMs, fixedAtMs }] }
// Returns { colour: 'red' | 'yellow' | 'green' | null, reason, category, sinceMs }
// colour null = "not decided by override or report" (the app would then look at rain).
// sinceMs = when the deciding cause started: the override's updatedAt (falls back to its end time),
// or the createdAt of the latest active confirmed report. Used for a stable leave-now eventId.
function zoneState(zone, nowMs) {
  const override = parseColour(zone.staffOverride);
  const until = zone.staffOverrideUntilMs;
  if (override && until != null && nowMs < until && until - nowMs <= MAX_OVERRIDE_MS) {
    const sinceMs = zone.overrideSetAtMs != null ? zone.overrideSetAtMs : until;
    return { colour: override, reason: 'staff_override', category: null, sinceMs };
  }
  const active = (zone.reports || [])
    .filter((r) => isActiveConfirmedReport(r, nowMs))
    .sort((a, b) => b.createdAtMs - a.createdAtMs)[0];
  if (active) {
    return { colour: 'red', reason: 'confirmed_report', category: active.category || null, sinceMs: active.createdAtMs };
  }
  return { colour: null, reason: 'none', category: null, sinceMs: null };
}

function isRed(zone, nowMs) {
  return zoneState(zone, nowMs).colour === 'red';
}

module.exports = { STALE_REPORT_MS, MAX_OVERRIDE_MS, parseColour, zoneState, isRed };
