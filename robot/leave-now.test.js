'use strict';
// Tests for the red-zone rule (parity with the app) and the leave-now decision.
// Run: node --test robot/leave-now.test.js   ALL data here is SIMULATED (fake Firestore and FCM).

const test = require('node:test');
const assert = require('node:assert/strict');
const R = require('./zone-rules');
const LN = require('./leave-now-logic');

const now = 1_700_000_000_000; // same clock as ZoneColourRulesTest.kt
const MIN = 60_000;
const HOUR = 60 * MIN;
const report = (status, createdAgoMs, fixedAgoMs = null, category = 'flood') => ({
  status, category, createdAtMs: now - createdAgoMs, fixedAtMs: fixedAgoMs == null ? null : now - fixedAgoMs,
});

// ---------- Parity with app/src/test/.../ZoneColourRulesTest.kt (red part) ----------
test('P-01 staff override (green) beats a confirmed report', () => {
  const s = R.zoneState({ staffOverride: 'green', staffOverrideUntilMs: now + 2 * HOUR, reports: [report('confirmed', 10 * MIN)] }, now);
  assert.equal(s.colour, 'green');
  assert.equal(s.reason, 'staff_override');
});
test('P-02 expired staff override falls through to the confirmed report (red)', () => {
  const s = R.zoneState({ staffOverride: 'green', staffOverrideUntilMs: now - 1, reports: [report('confirmed', 10 * MIN)] }, now);
  assert.equal(s.colour, 'red');
  assert.equal(s.reason, 'confirmed_report');
});
test('P-03 confirmed report makes the zone red and keeps its category', () => {
  const s = R.zoneState({ reports: [report('confirmed', 2 * HOUR)] }, now);
  assert.equal(s.colour, 'red');
  assert.equal(s.category, 'flood');
});
test('P-04 confirmed report exactly 6 h old is stale (not red)', () => {
  assert.equal(R.isRed({ reports: [report('confirmed', 6 * HOUR)] }, now), false);
});
test('P-04b confirmed report 1 ms under 6 h is still red', () => {
  assert.equal(R.isRed({ reports: [report('confirmed', 6 * HOUR - 1)] }, now), true);
});
test('P-05 fixed report stops counting at once', () => {
  assert.equal(R.isRed({ reports: [report('confirmed', 5 * MIN, 1 * MIN)] }, now), false);
});
test('P-06 unconfirmed report never makes the zone red', () => {
  assert.equal(R.isRed({ reports: [report('unconfirmed', 5 * MIN)] }, now), false);
});
test('P-07 staff override red makes the zone red with no report', () => {
  assert.equal(R.isRed({ staffOverride: 'red', staffOverrideUntilMs: now + HOUR, reports: [] }, now), true);
});
test('P-08 override ending more than 12 h away is ignored (bad value)', () => {
  assert.equal(R.isRed({ staffOverride: 'red', staffOverrideUntilMs: now + 12 * HOUR + 1, reports: [] }, now), false);
  assert.equal(R.isRed({ staffOverride: 'red', staffOverrideUntilMs: now + 12 * HOUR, reports: [] }, now), true);
});
test('P-09 status and override colour are case-insensitive, like the app', () => {
  assert.equal(R.isRed({ reports: [report('Confirmed', 5 * MIN)] }, now), true);
  assert.equal(R.isRed({ staffOverride: ' RED ', staffOverrideUntilMs: now + HOUR, reports: [] }, now), true);
});
test('P-10 report with no createdAt is ignored', () => {
  assert.equal(R.isRed({ reports: [{ status: 'confirmed', createdAtMs: null, fixedAtMs: null }] }, now), false);
});

// ---------- Leave-now decision ----------
function fakes({ zones = {}, state = {}, failSend = [], failRead = [], failMark = [] } = {}) {
  const sent = [];
  const store = JSON.parse(JSON.stringify(state));
  const deps = {
    nowMs: now,
    log: () => {},
    zones,
    getAlertState: async (z) => { if (failRead.includes(z)) throw new Error('read error'); return store[z] || null; },
    sendToTopic: async (m) => { if (failSend.includes(m.data.zoneId)) throw new Error('fcm error'); sent.push(m); },
    markAlerted: async (z, id) => { if (failMark.includes(z)) throw new Error('write error'); store[z] = { isRedAlerted: true, redEventId: id }; },
    markCleared: async (z) => { store[z] = { ...(store[z] || {}), isRedAlerted: false }; },
  };
  return { deps, sent, store };
}
const redZ5 = { Z5: { reports: [report('confirmed', 10 * MIN)] } };

test('LN-01 newly red zone: one leave_now to that zone topic only, then flag set', async () => {
  const f = fakes({ zones: redZ5 });
  const r = await LN.runLeaveNow(f.deps);
  assert.equal(r.status, 'alerted');
  assert.equal(f.sent.length, 1);
  assert.equal(f.sent[0].topic, 'rain_z5');
  assert.equal(f.store.Z5.isRedAlerted, true);
  // eventId = when the red period started (the confirmed report's createdAt, 10 min before now)
  assert.equal(f.store.Z5.redEventId, `red_Z5_${Math.floor((now - 10 * MIN) / 1000)}`);
});

test('LN-02 payload: type leave_now, zoneId, eventId (strings), high priority, no notification block', () => {
  const m = LN.buildLeaveNowMessage('rain_z5', 'Z5', 'red_Z5_1700000000');
  assert.deepEqual(m.data, { type: 'leave_now', zoneId: 'Z5', eventId: 'red_Z5_1700000000' });
  assert.equal(m.android.priority, 'high');
  assert.equal(m.notification, undefined);
});

test('LN-03 still red on the next run: not sent again', async () => {
  const f = fakes({ zones: redZ5 });
  await LN.runLeaveNow(f.deps);
  f.deps.nowMs = now + 15 * MIN;
  const r2 = await LN.runLeaveNow(f.deps);
  assert.equal(f.sent.length, 1);
  assert.deepEqual(r2.alreadyAlerted, ['Z5']);
  assert.equal(r2.status, 'no_new_red');
});

test('LN-04 zone no longer red: flag cleared, nothing sent', async () => {
  const f = fakes({ zones: {}, state: { Z5: { isRedAlerted: true, redEventId: 'red_Z5_1' } } });
  const r = await LN.runLeaveNow(f.deps);
  assert.deepEqual(r.cleared, ['Z5']);
  assert.equal(f.store.Z5.isRedAlerted, false);
  assert.equal(f.sent.length, 0);
});

test('LN-05 red -> fixed -> red again: a new alert with a new eventId', async () => {
  const f = fakes({ zones: redZ5 });
  await LN.runLeaveNow(f.deps); // red, alerted
  f.deps.zones = { Z5: { reports: [report('confirmed', 10 * MIN, 1 * MIN)] } }; // fixed
  f.deps.nowMs = now + 15 * MIN;
  await LN.runLeaveNow(f.deps); // cleared
  f.deps.zones = { Z5: { reports: [{ status: 'confirmed', category: 'flood', createdAtMs: now + 25 * MIN, fixedAtMs: null }] } };
  f.deps.nowMs = now + 30 * MIN;
  await LN.runLeaveNow(f.deps); // red again
  assert.equal(f.sent.length, 2);
  assert.notEqual(f.sent[0].data.eventId, f.sent[1].data.eventId);
});

test('LN-06 FCM send fails: flag NOT set, so the next run tries again', async () => {
  const f = fakes({ zones: redZ5, failSend: ['Z5'] });
  const r = await LN.runLeaveNow(f.deps);
  assert.equal(r.status, 'partial_failure');
  assert.equal(f.store.Z5, undefined);
  f.deps.sendToTopic = async (m) => { f.sent.push(m); };
  await LN.runLeaveNow(f.deps);
  assert.equal(f.sent.length, 1);
  assert.equal(f.store.Z5.isRedAlerted, true);
});

test('LN-07 the rain-warning cooldown never stops a red-zone alert', async () => {
  // 1) Neither leave-now file refers to the rain cooldown collection, so it cannot be read or written.
  const fs = require('fs');
  const path = require('path');
  for (const file of ['leave-now-logic.js', 'leave-now.js']) {
    const src = fs.readFileSync(path.join(__dirname, file), 'utf8');
    assert.equal(src.includes('zoneWarningCooldowns'), false, `${file} mentions the rain cooldown`);
  }
  // 2) The decision has no cooldown input at all, and a red zone is alerted straight away.
  const f = fakes({ zones: redZ5 });
  assert.equal(Object.keys(f.deps).some((k) => /cooldown/i.test(k)), false);
  const r = await LN.runLeaveNow(f.deps);
  assert.equal(r.sent[0], 'rain_z5');
});

test('LN-08 two zones red: each gets its own message on its own topic', async () => {
  const f = fakes({ zones: { ...redZ5, Z2: { staffOverride: 'red', staffOverrideUntilMs: now + HOUR, reports: [] } } });
  await LN.runLeaveNow(f.deps);
  assert.deepEqual(f.sent.map((m) => m.topic).sort(), ['rain_z2', 'rain_z5']);
});

test('LN-09 unconfirmed (grey) report: no leave-now', async () => {
  const f = fakes({ zones: { Z5: { reports: [report('unconfirmed', 5 * MIN)] } } });
  const r = await LN.runLeaveNow(f.deps);
  assert.equal(f.sent.length, 0);
  assert.equal(r.status, 'no_new_red');
});

test('LN-10 staff override green on a zone with a confirmed report: no leave-now (app shows green)', async () => {
  const f = fakes({ zones: { Z5: { staffOverride: 'green', staffOverrideUntilMs: now + HOUR, reports: [report('confirmed', 5 * MIN)] } } });
  await LN.runLeaveNow(f.deps);
  assert.equal(f.sent.length, 0);
});

test('LN-11 state cannot be read for a zone: that zone is skipped, others still run', async () => {
  const f = fakes({ zones: { ...redZ5, Z2: { staffOverride: 'red', staffOverrideUntilMs: now + HOUR, reports: [] } }, failRead: ['Z5'] });
  const r = await LN.runLeaveNow(f.deps);
  assert.deepEqual(f.sent.map((m) => m.topic), ['rain_z2']);
  assert.equal(r.status, 'partial_failure');
});

test('LN-12 sent but flag write fails: reported, and the resend next run has the SAME eventId', async () => {
  const f = fakes({ zones: redZ5, failMark: ['Z5'] });
  const r = await LN.runLeaveNow(f.deps);
  assert.equal(f.sent.length, 1);
  assert.equal(r.failed[0].reason, 'sent but state not recorded');
  f.deps.markAlerted = async (z, id) => { f.store[z] = { isRedAlerted: true, redEventId: id }; };
  f.deps.nowMs = now + 15 * MIN;
  await LN.runLeaveNow(f.deps);
  assert.equal(f.sent.length, 2);
  assert.equal(f.sent[1].data.eventId, f.sent[0].data.eventId); // phone can de-duplicate by ID
});

test('LN-15 staff red: eventId uses when staff set the override (zones.updatedAt)', async () => {
  const setAt = now - 3 * MIN;
  const f = fakes({ zones: { Z2: { staffOverride: 'red', staffOverrideUntilMs: now + HOUR, overrideSetAtMs: setAt, reports: [] } } });
  await LN.runLeaveNow(f.deps);
  assert.equal(f.sent[0].data.eventId, `red_Z2_${Math.floor(setAt / 1000)}`);
});

test('LN-16 same red period on two runs gives the same eventId; a new report after a fix gives a new one', () => {
  const z = { reports: [report('confirmed', 10 * MIN)] };
  const a = LN.redEventId('Z5', R.zoneState(z, now).sinceMs, now);
  const b = LN.redEventId('Z5', R.zoneState(z, now + 15 * MIN).sinceMs, now + 15 * MIN);
  assert.equal(a, b);
  const later = { reports: [{ status: 'confirmed', category: 'flood', createdAtMs: now + 20 * MIN, fixedAtMs: null }] };
  assert.notEqual(LN.redEventId('Z5', R.zoneState(later, now + 30 * MIN).sinceMs, now + 30 * MIN), a);
});

test('LN-13 dry run: decides but sends and writes nothing', async () => {
  const f = fakes({ zones: redZ5, state: { Z2: { isRedAlerted: true } } });
  const r = await LN.runLeaveNow({ ...f.deps, dryRun: true });
  assert.equal(r.status, 'dry_run');
  assert.equal(f.sent.length, 0);
  assert.equal(f.store.Z5, undefined);
  assert.equal(f.store.Z2.isRedAlerted, true);
});

test('LN-14 test topic: sends to the test topic, never reads or writes state', async () => {
  const f = fakes({ zones: redZ5, failRead: ['Z5'] });
  const r = await LN.runLeaveNow({ ...f.deps, testTopic: 'test' });
  assert.equal(f.sent[0].topic, 'test');
  assert.equal(f.sent[0].data.zoneId, 'Z5');
  assert.equal(f.store.Z5, undefined);
  assert.equal(r.status, 'alerted');
});

test('LN-17 load-test and demo-storm reports are ignored, real ones are not', () => {
  assert.equal(LN.isIgnoredReportId('LOADTEST_r1_a'), true);
  assert.equal(LN.isIgnoredReportId('DEMO_STORM_Z7_FLOOD'), true);
  assert.equal(LN.isIgnoredReportId('DEMO_STORM_Z5_TREE'), true);
  assert.equal(LN.isIgnoredReportId('abc123realReport'), false);
  assert.equal(LN.isIgnoredReportId('demo_storm_lowercase'), false);
  assert.equal(LN.isIgnoredReportId(undefined), false);
  assert.deepEqual([...LN.IGNORED_REPORT_PREFIXES], ['LOADTEST_', 'DEMO_STORM_']);
});

test('LN-18 leave-now.js uses the shared skip rule (no hard-coded prefix)', () => {
  const src = require('fs').readFileSync(require('path').join(__dirname, 'leave-now.js'), 'utf8');
  assert.ok(src.includes('isIgnoredReportId(d.id)'));
  assert.equal(src.includes("startsWith('LOADTEST_')"), false);
});
