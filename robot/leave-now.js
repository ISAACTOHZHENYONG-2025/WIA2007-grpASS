'use strict';
// Leave-now job (FR4.3): reads zones + recent reports, finds zones that just turned red (same rule
// as the app), sends one leave_now message per newly red zone, and keeps zoneRedAlerts/{zoneId}.
// Runs in GitHub Actions after the rain check. Needs secret FIREBASE_SERVICE_ACCOUNT (never printed).
//
// Optional env (manual runs only; scheduled runs leave them empty = live mode):
//   DRY_RUN=true            decide and log only, no FCM send, no Firestore write
//   TEST_TOPIC=test         send new red-zone messages to this topic instead, state not read or written
//   SIMULATE_RED_ZONE=Z5    SIMULATION: pretend Z5 has a confirmed report from 1 min ago.
//                           Only allowed together with DRY_RUN or TEST_TOPIC.

const { initializeApp, cert } = require('firebase-admin/app');
const { getFirestore, FieldValue, Timestamp } = require('firebase-admin/firestore');
const { getMessaging } = require('firebase-admin/messaging');
const { ZONES, myt } = require('./rain-logic');
const { STALE_REPORT_MS } = require('./zone-rules');
const { runLeaveNow, isIgnoredReportId } = require('./leave-now-logic');

const log = (m) => console.log(m);
const toMs = (v) => (v && typeof v.toMillis === 'function' ? v.toMillis() : null);

async function readZones(db, nowMs) {
  const zones = Object.fromEntries(ZONES.map((z) => [z, { zoneId: z, reports: [] }]));
  const zoneSnap = await db.collection('zones').get();
  zoneSnap.forEach((d) => {
    if (!zones[d.id]) return;
    zones[d.id].staffOverride = d.get('staffOverride') ?? null;
    zones[d.id].staffOverrideUntilMs = toMs(d.get('staffOverrideUntil'));
    zones[d.id].overrideSetAtMs = toMs(d.get('updatedAt')); // the admin page sets this with the override
  });
  // Same window as the app's map query (createdAt within the last 6 h).
  const since = Timestamp.fromMillis(nowMs - STALE_REPORT_MS);
  const reportSnap = await db.collection('reports').where('createdAt', '>', since).get();
  reportSnap.forEach((d) => {
    if (isIgnoredReportId(d.id)) return; // load-test and demo-storm reports never trigger leave-now
    const zoneId = d.get('zoneId');
    if (!zones[zoneId]) return;
    zones[zoneId].reports.push({
      status: d.get('status') || 'unconfirmed',
      category: d.get('category') || null,
      createdAtMs: toMs(d.get('createdAt')),
      fixedAtMs: toMs(d.get('fixedAt')),
    });
  });
  return zones;
}

async function main() {
  const nowMs = Date.now();
  const dryRun = process.env.DRY_RUN === 'true';
  const testTopic = (process.env.TEST_TOPIC || '').trim();
  const simZone = (process.env.SIMULATE_RED_ZONE || '').trim().toUpperCase();

  if (testTopic && !/^[a-zA-Z0-9-_.~%]+$/.test(testTopic)) throw new Error('TEST_TOPIC has invalid characters.');
  if (simZone && !ZONES.includes(simZone)) throw new Error('SIMULATE_RED_ZONE must be Z1 to Z10.');
  if (simZone && !dryRun && !testTopic) {
    throw new Error('SIMULATE_RED_ZONE needs dry_run or test_topic, so a simulation never reaches real zone topics or state.');
  }

  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  if (!raw) throw new Error('Secret FIREBASE_SERVICE_ACCOUNT is missing or empty.');
  let creds;
  try { creds = JSON.parse(raw); } catch (e) { throw new Error('FIREBASE_SERVICE_ACCOUNT is not valid JSON.'); }
  initializeApp({ credential: cert(creds) });
  const db = getFirestore();
  const messaging = getMessaging();

  log(`Leave-now check at: ${new Date(nowMs).toISOString()} (UTC) = ${myt(nowMs)}`);
  log(`Mode: ${dryRun ? 'DRY RUN' : 'LIVE'}${testTopic ? `, test topic "${testTopic}"` : ', zone topics rain_z1..rain_z10'}`);
  log(`Project: ${creds.project_id}`);

  const zones = await readZones(db, nowMs);
  if (simZone) {
    log(`SIMULATION: ${simZone} given a confirmed report from 1 min ago.`);
    zones[simZone].reports.push({ status: 'confirmed', category: 'flood', createdAtMs: nowMs - 60 * 1000, fixedAtMs: null });
  }

  const ref = (zoneId) => db.collection('zoneRedAlerts').doc(zoneId);
  const result = await runLeaveNow({
    nowMs,
    log,
    zones,
    dryRun,
    testTopic: testTopic || undefined,
    getAlertState: async (zoneId) => {
      const snap = await ref(zoneId).get();
      return snap.exists ? { isRedAlerted: snap.get('isRedAlerted') === true, redEventId: snap.get('redEventId') } : null;
    },
    sendToTopic: async (message) => { await messaging.send(message); },
    markAlerted: async (zoneId, eventId) => {
      await ref(zoneId).set({
        isRedAlerted: true,
        redEventId: eventId,
        lastLeaveNowSentAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
    },
    markCleared: async (zoneId) => {
      await ref(zoneId).set({ isRedAlerted: false, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    },
  });

  log(`LEAVE-NOW RESULT: ${result.status} | sent ${result.sent.length} | still alerted ${result.alreadyAlerted.length} | cleared ${result.cleared.length} | failed ${result.failed.length}`);
  if (result.status === 'partial_failure') process.exitCode = 1;
}

main().catch((err) => {
  console.error('FAILED:', err.message);
  process.exit(1);
});
