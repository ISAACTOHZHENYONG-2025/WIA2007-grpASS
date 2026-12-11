'use strict';
// NFR1 speed test (Ker Li). Simulates 50 phones watching the map while test accounts confirm
// reports through the app's real confirm transaction, and logs how long each change takes to reach
// every simulated phone. Jingying writes the speed analysis from the CSV files.
//
// NFR1: a confirmed report turns the zone red on other phones within 5 s, with 50 phones using the app.
//
// Design agreed with Jingying (11 Dec 2026):
//  1. The writer logs t0 (just before the confirm transaction). latency = receive - t0, on one clock
//     (writers and listeners run in this one process).
//  2. Writers and listeners are separate Firebase app instances. Only events with
//     metadata.fromCache == false and hasPendingWrites == false are counted.
//  3. At least 10 rounds; prints average / median / worst / missed.
//  4. Confirmations go through the same transaction as ReportRepository.confirmReport, signed in as
//     test accounts. Reports are LOADTEST_<runId>_<round>, marked fixed after each round and deleted at the end.
//  5. Also logs each listener's time to first snapshot (the "ready within 5 s" half of NFR1).
//  6. Dry run on the emulator first, then once on the real project (after checking real rules are deployed).
//
// Usage (from this folder, after `npm install`):
//   Emulator:  firebase emulators:start --only firestore,auth --project rainready-app   (repo root, other terminal)
//              node nfr1-load-test.js --mode emulator
//   Real:      node nfr1-load-test.js --mode real --i-checked-rules
//              needs env FIREBASE_WEB_CONFIG (web app config JSON), LOADTEST_ACCOUNTS ("email:password,email:password"),
//              and admin access for setup/cleanup: FIREBASE_SERVICE_ACCOUNT (JSON) or GOOGLE_APPLICATION_CREDENTIALS.
//   Cleanup:   node nfr1-load-test.js --mode real --cleanup-only all      (deletes every LOADTEST_ report)
//
// Options: --listeners 50  --rounds 10  --gap-sec 12  --zone Z1  --out results

const fs = require('fs');
const path = require('path');
const { summarise, csvLine } = require('./stats');

// ---------- options ----------
function parseArgs(argv) {
  const o = { mode: null, listeners: 50, rounds: 10, gapSec: 12, zone: 'Z1', out: 'results', iCheckedRules: false, cleanupOnly: null };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const next = () => argv[++i];
    if (a === '--mode') o.mode = next();
    else if (a === '--listeners') o.listeners = Number(next());
    else if (a === '--rounds') o.rounds = Number(next());
    else if (a === '--gap-sec') o.gapSec = Number(next());
    else if (a === '--zone') o.zone = String(next()).toUpperCase();
    else if (a === '--out') o.out = next();
    else if (a === '--i-checked-rules') o.iCheckedRules = true;
    else if (a === '--cleanup-only') o.cleanupOnly = next();
    else throw new Error(`Unknown option ${a}`);
  }
  if (!['emulator', 'real'].includes(o.mode)) throw new Error('Use --mode emulator or --mode real.');
  if (!(o.listeners >= 1 && o.listeners <= 200)) throw new Error('--listeners must be 1 to 200.');
  if (!(o.rounds >= 1)) throw new Error('--rounds must be at least 1.');
  if (!(o.gapSec >= 8)) throw new Error('--gap-sec must be at least 8 (two confirms + waiting).');
  if (!/^Z([1-9]|10)$/.test(o.zone)) throw new Error('--zone must be Z1 to Z10.');
  if (o.mode === 'real' && !o.cleanupOnly && !o.iCheckedRules) {
    throw new Error('Real mode: first check in the Firebase console that the real security rules are deployed (the test-mode rule expired 6 Dec), then add --i-checked-rules.');
  }
  return o;
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const PROJECT = 'rainready-app';
const EMU = { firestoreHost: '127.0.0.1', firestorePort: 8080, authHost: 'http://127.0.0.1:9099' };
// Report position: the first building of the chosen zone in the app's own campus file, rounded to
// 4 decimals (about 10-20 m) like real reports (DATA_LAYOUT 3.2).
function zonePoint(zoneId) {
  const file = path.join(__dirname, '..', '..', 'app', 'src', 'main', 'assets', 'buildings.json');
  const b = JSON.parse(fs.readFileSync(file, 'utf8')).buildings.find((x) => x.zoneId === zoneId);
  if (!b) throw new Error(`No building in ${zoneId} in buildings.json.`);
  return [Math.round(b.latitude * 1e4) / 1e4, Math.round(b.longitude * 1e4) / 1e4, b.buildingId];
}

// ---------- admin (setup and cleanup only, never used for measured writes) ----------
function adminDb(mode) {
  const { initializeApp, cert, applicationDefault } = require('firebase-admin/app');
  const { getFirestore } = require('firebase-admin/firestore');
  const { getAuth } = require('firebase-admin/auth');
  if (mode === 'emulator') {
    process.env.FIRESTORE_EMULATOR_HOST = `${EMU.firestoreHost}:${EMU.firestorePort}`;
    process.env.FIREBASE_AUTH_EMULATOR_HOST = EMU.authHost.replace('http://', '');
    const app = initializeApp({ projectId: PROJECT }, 'admin');
    return { db: getFirestore(app), auth: getAuth(app) };
  }
  if (process.env.FIRESTORE_EMULATOR_HOST) throw new Error('Unset FIRESTORE_EMULATOR_HOST for real mode.');
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  const credential = raw ? cert(JSON.parse(raw)) : applicationDefault();
  const app = initializeApp({ credential }, 'admin');
  return { db: getFirestore(app), auth: getAuth(app) };
}

async function cleanup(db, prefix) {
  const { FieldPath } = require('firebase-admin/firestore');
  const end = prefix + '';
  const snap = await db.collection('reports').where(FieldPath.documentId(), '>=', prefix).where(FieldPath.documentId(), '<=', end).get();
  let n = 0;
  for (const doc of snap.docs) {
    // Every subcollection under the report (confirmations today; flags and photos if any ever appear),
    // then the report itself and its reports_private row.
    for (const sub of await doc.ref.listCollections()) {
      const subDocs = await sub.get();
      for (let i = 0; i < subDocs.docs.length; i += 400) {
        const batch = db.batch();
        subDocs.docs.slice(i, i + 400).forEach((c) => batch.delete(c.ref));
        await batch.commit();
      }
    }
    const batch = db.batch();
    batch.delete(doc.ref);
    batch.delete(db.collection('reports_private').doc(doc.id));
    await batch.commit();
    n++;
  }
  return n;
}

// ---------- client side (what a phone does) ----------
function clientApp(name, mode) {
  const { initializeApp } = require('firebase/app');
  const { getFirestore, connectFirestoreEmulator } = require('firebase/firestore');
  let config;
  if (mode === 'emulator') config = { apiKey: 'fake-api-key-emulator', projectId: PROJECT, authDomain: `${PROJECT}.firebaseapp.com` };
  else {
    if (!process.env.FIREBASE_WEB_CONFIG) throw new Error('Real mode needs env FIREBASE_WEB_CONFIG (web app config JSON from the Firebase console).');
    config = JSON.parse(process.env.FIREBASE_WEB_CONFIG);
  }
  const app = initializeApp(config, name); // separate instance = separate cache and connection
  const db = getFirestore(app);
  if (mode === 'emulator') connectFirestoreEmulator(db, EMU.firestoreHost, EMU.firestorePort);
  return { app, db };
}

// Same transaction as ReportRepository.confirmReport + ConfirmationRules.nextState (student path).
async function confirmReport(db, uid, reportId) {
  const { doc, runTransaction, serverTimestamp } = require('firebase/firestore');
  const reportRef = doc(db, 'reports', reportId);
  const confirmRef = doc(db, 'reports', reportId, 'confirmations', uid);
  return runTransaction(db, async (tx) => {
    const reportSnap = await tx.get(reportRef);
    if (!reportSnap.exists()) throw new Error('Report not found.');
    const confirmSnap = await tx.get(confirmRef);
    const currentCount = reportSnap.get('confirmCount') ?? 1;
    const currentStatus = reportSnap.get('status') ?? 'unconfirmed';
    if (confirmSnap.exists()) throw new Error('You have already confirmed this report.');
    if (currentStatus === 'fixed') throw new Error('This report has already been marked fixed.');
    const updatedCount = currentCount + 1;
    const nextStatus = updatedCount >= 3 && currentStatus === 'unconfirmed' ? 'confirmed' : currentStatus;
    tx.set(confirmRef, { userId: uid, createdAt: serverTimestamp() });
    tx.update(reportRef, { confirmCount: updatedCount, status: nextStatus });
    return { updatedCount, nextStatus };
  });
}

async function signInWriters(mode, adminAuth, runId) {
  const { getAuth, connectAuthEmulator, signInWithEmailAndPassword } = require('firebase/auth');
  let accounts;
  if (mode === 'emulator') {
    accounts = [];
    for (let k = 1; k <= 2; k++) {
      const email = `loadtest${k}@siswa.um.edu.my`;
      const password = `emulator-only-${k}`;
      try { await adminAuth.createUser({ email, password, emailVerified: true }); } catch (e) { if (!/exists/.test(e.code || e.message)) throw e; }
      accounts.push({ email, password });
    }
  } else {
    const raw = process.env.LOADTEST_ACCOUNTS || '';
    accounts = raw.split(',').map((x) => x.trim()).filter(Boolean).map((x) => {
      const i = x.indexOf(':');
      return { email: x.slice(0, i), password: x.slice(i + 1) };
    });
    if (accounts.length < 2) throw new Error('Real mode needs LOADTEST_ACCOUNTS with at least 2 verified UM test accounts ("email:password,email:password").');
  }
  const writers = [];
  for (let k = 0; k < accounts.length; k++) {
    const { app, db } = clientApp(`writer-${runId}-${k + 1}`, mode);
    const auth = getAuth(app);
    if (mode === 'emulator') connectAuthEmulator(auth, EMU.authHost, { disableWarnings: true });
    const cred = await signInWithEmailAndPassword(auth, accounts[k].email, accounts[k].password);
    if (!cred.user.emailVerified) throw new Error(`${accounts[k].email} is not verified; the rules will refuse its confirmations.`);
    writers.push({ app, db, uid: cred.user.uid, label: `writer${k + 1}` });
  }
  return writers;
}

// ---------- main ----------
async function main() {
  const o = parseArgs(process.argv.slice(2));
  const admin = adminDb(o.mode);

  if (o.cleanupOnly) {
    const prefix = o.cleanupOnly === 'all' ? 'LOADTEST_' : `LOADTEST_${o.cleanupOnly}_`;
    console.log(`Deleted ${await cleanup(admin.db, prefix)} report(s) starting with ${prefix}.`);
    process.exit(0);
  }

  const { Timestamp: ClientTs, collection, query, where, onSnapshot } = require('firebase/firestore');
  const { deleteApp } = require('firebase/app');
  const { Timestamp: AdminTs, FieldValue } = require('firebase-admin/firestore');

  const runId = `${o.mode === 'real' ? 'R' : 'E'}${new Date().toISOString().replace(/[-:T]/g, '').slice(0, 12)}`;
  const prefix = `LOADTEST_${runId}_`;
  fs.mkdirSync(o.out, { recursive: true });
  console.log(`NFR1 load test ${runId}: mode ${o.mode}, ${o.listeners} listeners, ${o.rounds} rounds, ${o.gapSec} s apart, zone ${o.zone}`);

  const writers = await signInWriters(o.mode, admin.auth, runId);
  console.log(`Signed in ${writers.length} test account(s).`);

  // Listeners: like the map screen, each listens to zones + reports from the last 6 h.
  const received = new Map(); // `${listenerId}|${eventId}` -> row
  const ttfs = [];
  const listeners = [];
  const startMs = Date.now();
  for (let i = 1; i <= o.listeners; i++) {
    const listenerId = `L${String(i).padStart(2, '0')}`;
    const { app, db } = clientApp(`listener-${runId}-${i}`, o.mode);
    const subscribeMs = Date.now();
    let first = null;
    const q = query(collection(db, 'reports'), where('createdAt', '>', ClientTs.fromMillis(startMs - 6 * 3600 * 1000)));
    const unsubReports = onSnapshot(q, { includeMetadataChanges: true }, (snap) => {
      const now = Date.now();
      if (snap.metadata.fromCache) return;
      if (first == null) { first = now; ttfs.push({ listenerId, subscribeMs, firstSnapshotMs: now, ttfsMs: now - subscribeMs }); }
      for (const ch of snap.docChanges()) {
        const d = ch.doc;
        if (!d.id.startsWith(prefix) || d.metadata.hasPendingWrites) continue;
        const count = d.get('confirmCount');
        if (count < 2) continue; // the round's confirmations are counts 2 and 3
        const eventId = `${d.id}#c${count}`;
        const key = `${listenerId}|${eventId}`;
        if (!received.has(key)) received.set(key, { listenerId, eventId, receiveMs: now, docPath: `reports/${d.id}`, fromCache: false });
      }
    }, (err) => console.error(`${listenerId} listener error: ${err.message}`));
    const unsubZones = onSnapshot(collection(db, 'zones'), () => {}, () => {});
    listeners.push({ app, unsub: () => { unsubReports(); unsubZones(); } });
  }
  console.log(`Started ${o.listeners} listeners. Waiting for first snapshots...`);
  await sleep(8000);

  const events = []; // { eventId, round, writer, t0Ms, commitMs, docPath, status }
  const [lat, lng, near] = zonePoint(o.zone);
  console.log(`Test reports go in ${o.zone} near ${near} (${lat}, ${lng}).`);
  try {
    for (let r = 1; r <= o.rounds; r++) {
      const roundStart = Date.now();
      const reportId = `${prefix}${String(r).padStart(2, '0')}`;
      // Setup (not measured): a fresh unconfirmed report, as if just reported (confirmCount 1).
      await admin.db.collection('reports').doc(reportId).set({
        zoneId: o.zone, category: 'flood', note: `NFR1 LOAD TEST ${runId}`, lat, lng,
        createdAt: AdminTs.now(), status: 'unconfirmed', confirmCount: 1, photoCount: 0, flagCount: 0, fixedAt: null,
      });
      await sleep(2000);
      for (const [k, w] of [writers[0], writers[1]].entries()) {
        const t0Ms = Date.now();
        try {
          const res = await confirmReport(w.db, w.uid, reportId);
          events.push({ eventId: `${reportId}#c${res.updatedCount}`, round: r, writer: w.label, t0Ms, commitMs: Date.now(), docPath: `reports/${reportId}`, status: res.nextStatus });
        } catch (e) {
          console.error(`Round ${r}: confirm ${k + 1} failed: ${e.message}`);
        }
        await sleep(2000);
      }
      const wait = o.gapSec * 1000 - (Date.now() - roundStart);
      if (wait > 0) await sleep(wait);
      // Not measured: mark fixed so the zone does not stay red for real users.
      await admin.db.collection('reports').doc(reportId).update({ status: 'fixed', fixedAt: FieldValue.serverTimestamp() });
      const got = events.filter((e) => e.round === r).map((e) => e.eventId);
      const n = [...received.values()].filter((x) => got.includes(x.eventId)).length;
      console.log(`Round ${r}/${o.rounds}: ${got.length} confirm(s), ${n}/${got.length * o.listeners} deliveries so far.`);
    }
    await sleep(5000); // last stragglers
  } finally {
    for (const l of listeners) l.unsub();
    const deleted = await cleanup(admin.db, prefix).catch((e) => { console.error(`Cleanup failed: ${e.message}. Run --cleanup-only ${runId}.`); return 0; });
    console.log(`Cleanup: deleted ${deleted} LOADTEST report(s).`);
  }

  // ---------- write results ----------
  const rows = [];
  const missedByType = { c2: 0, c3: 0 };
  const latByType = { c2: [], c3: [] };
  for (const e of events) {
    for (let i = 1; i <= o.listeners; i++) {
      const listenerId = `L${String(i).padStart(2, '0')}`;
      const got = received.get(`${listenerId}|${e.eventId}`);
      const type = e.eventId.endsWith('#c3') ? 'c3' : 'c2';
      if (got) {
        const latencyMs = got.receiveMs - e.t0Ms;
        latByType[type].push(latencyMs);
        rows.push([runId, e.eventId, listenerId, e.t0Ms, got.receiveMs, latencyMs, e.docPath, got.fromCache, e.commitMs]);
      } else {
        missedByType[type]++;
        rows.push([runId, e.eventId, listenerId, e.t0Ms, null, null, e.docPath, null, e.commitMs]);
      }
    }
  }
  const header = ['runId', 'eventId', 'listenerId', 't0Ms', 'receiveMs', 'latencyMs', 'docPath', 'fromCache', 'commitMs'];
  const eventsFile = path.join(o.out, `nfr1_${runId}_events.csv`);
  fs.writeFileSync(eventsFile, [header, ...rows].map(csvLine).join('\n') + '\n');
  const ttfsFile = path.join(o.out, `nfr1_${runId}_first_snapshot.csv`);
  fs.writeFileSync(ttfsFile, [['runId', 'listenerId', 'subscribeMs', 'firstSnapshotMs', 'ttfsMs'], ...ttfs.map((t) => [runId, t.listenerId, t.subscribeMs, t.firstSnapshotMs, t.ttfsMs])].map(csvLine).join('\n') + '\n');

  const all = summarise([...latByType.c2, ...latByType.c3], missedByType.c2 + missedByType.c3);
  const red = summarise(latByType.c3, missedByType.c3);
  const first = summarise(ttfs.map((t) => t.ttfsMs), o.listeners - ttfs.length);
  console.log('\n=== Summary (Jingying writes the analysis; these are the raw numbers) ===');
  console.log(`Confirm events: ${events.length} of ${o.rounds * 2} expected`);
  console.log(`All confirmations  : ${JSON.stringify(all)}`);
  console.log(`Turns red (3rd)    : ${JSON.stringify(red)}`);
  console.log(`Time to first snap : ${JSON.stringify(first)}`);
  console.log(`Files: ${eventsFile}, ${ttfsFile}`);

  await Promise.all([...listeners, ...writers].map((x) => deleteApp(x.app).catch(() => {})));
  process.exit(0);
}

main().catch((err) => {
  console.error('FAILED:', err.message);
  process.exit(1);
});
