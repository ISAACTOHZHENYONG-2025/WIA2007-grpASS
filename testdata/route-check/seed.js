'use strict';
// Loads one route-check test scenario into the LOCAL Firestore emulator (never the real project).
//
//   node testdata/route-check/seed.js list            show the scenarios
//   node testdata/route-check/seed.js RC-03           empty the emulator, then write RC-03's rows
//   node testdata/route-check/seed.js RC-03 --dry-run print the rows without writing
//   node testdata/route-check/seed.js clear           empty the emulator
//
// Needs: firebase emulators:start --only firestore --project rainready-app (port 8080)
//        FIRESTORE_EMULATOR_HOST=127.0.0.1:8080, and npm install --no-save firebase-admin@14.5.1
// Rows follow docs/DATA_LAYOUT.md 3.1 (zones) and 3.2 (reports). Owner: Ker Li.

const fs = require('fs');
const path = require('path');

const PROJECT = 'rainready-app';
const MIN = 60 * 1000;
const here = __dirname;
const scenarios = JSON.parse(fs.readFileSync(path.join(here, 'scenarios.json'), 'utf8')).scenarios;
const buildingsFile = path.join(here, '..', '..', 'app', 'src', 'main', 'assets', 'buildings.json');

function buildingsById() {
  const list = JSON.parse(fs.readFileSync(buildingsFile, 'utf8')).buildings;
  return Object.fromEntries(list.map((b) => [b.buildingId, b]));
}

// Rows for one scenario, as plain objects (times as Date). Exported so they can be checked without Firebase.
function rowsFor(scenario, nowMs, buildings) {
  const zones = scenario.zones.map((z) => ({
    id: z.zoneId,
    data: {
      staffOverride: z.staffOverride,
      staffOverrideUntil: new Date(nowMs + z.untilMinutes * MIN),
      updatedAt: new Date(nowMs),
    },
  }));
  const reports = scenario.reports.map((r) => {
    const b = buildings[r.near];
    if (!b) throw new Error(`${scenario.id}: unknown building "${r.near}"`);
    if (b.zoneId !== r.zoneId) throw new Error(`${scenario.id}: ${r.near} is in ${b.zoneId}, not ${r.zoneId}`);
    return {
      id: r.reportId,
      data: {
        zoneId: r.zoneId,
        category: r.category,
        note: `TEST DATA ${scenario.id}`,
        lat: Math.round(b.latitude * 10000) / 10000, // about 10-20 m, as DATA_LAYOUT asks
        lng: Math.round(b.longitude * 10000) / 10000,
        createdAt: new Date(nowMs - r.createdMinutesAgo * MIN),
        status: r.status,
        confirmCount: r.confirmCount,
        photoCount: 0, // test rows have no photos
        flagCount: 0,
        fixedAt: r.fixedMinutesAgo == null ? null : new Date(nowMs - r.fixedMinutesAgo * MIN),
      },
    };
  });
  return { zones, reports };
}

async function clearEmulator(host) {
  const url = `http://${host}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`;
  const res = await fetch(url, { method: 'DELETE' });
  if (!res.ok) throw new Error(`Could not empty the emulator (HTTP ${res.status})`);
}

async function main() {
  const [arg, flag] = process.argv.slice(2);
  const dryRun = flag === '--dry-run';

  if (!arg || arg === 'list') {
    for (const s of scenarios) {
      console.log(`${s.id.padEnd(6)} ${s.optional ? '(optional) ' : ''}${s.trip.from} -> ${s.trip.to}: ${s.expected.verdictText}  [${s.title}]`);
    }
    return;
  }

  const host = process.env.FIRESTORE_EMULATOR_HOST;
  if (!dryRun && !host) {
    throw new Error('FIRESTORE_EMULATOR_HOST is not set. This script only writes to the local emulator. Run: export FIRESTORE_EMULATOR_HOST=127.0.0.1:8080');
  }

  if (arg === 'clear') {
    await clearEmulator(host);
    console.log('Emulator emptied.');
    return;
  }

  const scenario = scenarios.find((s) => s.id.toLowerCase() === arg.toLowerCase());
  if (!scenario) throw new Error(`No scenario "${arg}". Run with "list" to see them.`);

  const nowMs = Date.now();
  const rows = rowsFor(scenario, nowMs, buildingsById());

  if (dryRun) {
    console.log(JSON.stringify(rows, null, 2));
    return;
  }

  // firebase-admin 14 has only the modular API (admin.firestore() no longer exists). Fix from Emmanuel.
  const { initializeApp } = require('firebase-admin/app');
  const { getFirestore } = require('firebase-admin/firestore');
  initializeApp({ projectId: PROJECT });
  const db = getFirestore();

  await clearEmulator(host);
  for (const z of rows.zones) await db.collection('zones').doc(z.id).set(z.data);
  for (const r of rows.reports) await db.collection('reports').doc(r.id).set(r.data);

  const e = scenario.expected;
  console.log(`Loaded ${scenario.id}: ${rows.zones.length} zone row(s), ${rows.reports.length} report row(s).`);
  console.log(`Now on the phone: route check ${scenario.trip.from} -> ${scenario.trip.to}`);
  console.log(`Expect: "${e.verdictText}" | highlighted ${e.highlightedPath ?? 'none'} | grey ${e.greyPaths.join(', ') || 'none'} | +${e.extraMinutes} min | leave early: ${e.leaveEarly ? 'yes' : 'no'} | cause ${e.causeZone ?? 'none'}`);
  if (e.notes) console.log(`Note: ${e.notes}`);
}

if (require.main === module) {
  main().catch((err) => {
    console.error('FAILED:', err.message);
    process.exit(1);
  });
}

module.exports = { rowsFor };
