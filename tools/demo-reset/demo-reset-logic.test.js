'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const {
  ZONE_IDS,
  COLLECTIONS_TO_CLEAR,
  REPORT_SUBCOLLECTIONS,
  ALLOWED_DEMO_TEST_ACCOUNTS,
  DEMO_STORM_PREFIX,
  parseArgs,
  resolveTarget,
  buildCleanZoneRows,
  buildSeededStormRows,
  isAllowedDemoTestAccount,
  runDemoReset,
} = require('./demo-reset-logic');

function makeFakeDeps(initialCollections = {}, initialUsers = []) {
  const store = new Map();
  for (const [col, docs] of Object.entries(initialCollections)) {
    store.set(col, new Map(Object.entries(docs)));
  }
  const users = [...initialUsers];
  const ops = [];

  return {
    store,
    users,
    ops,
    deps: {
      listDocIds: async (col) => Array.from((store.get(col) || new Map()).keys()),
      deleteDoc: async (col, id) => {
        ops.push(['delete', col, id]);
        if (store.has(col)) store.get(col).delete(id);
      },
      setDoc: async (col, id, data) => {
        ops.push(['set', col, id]);
        if (!store.has(col)) store.set(col, new Map());
        store.get(col).set(id, data);
      },
      listDemoUsers: async () => [...users],
      deleteUser: async (uid) => {
        ops.push(['deleteUser', uid]);
        const idx = users.findIndex((u) => u.uid === uid);
        if (idx >= 0) users.splice(idx, 1);
      },
    },
  };
}

test('DR-01 parseArgs parses valid flags and rejects unknown args', () => {
  const parsed = parseArgs(['--dry-run', '--seed-storm', '--reset-test-accounts', '--confirm-live']);
  assert.deepEqual(parsed, {
    help: false,
    dryRun: true,
    seedStorm: true,
    resetTestAccounts: true,
    confirmLive: true,
  });
  assert.throws(() => parseArgs(['--wipe-all']), /Unknown argument/);
});

test('DR-02 resolveTarget allows emulator without --confirm-live', () => {
  const target = resolveTarget({ FIRESTORE_EMULATOR_HOST: '127.0.0.1:8080' }, { dryRun: false, confirmLive: false });
  assert.equal(target.mode, 'emulator');
  assert.equal(target.emulatorHost, '127.0.0.1:8080');
});

test('DR-03 resolveTarget refuses live reset without --confirm-live', () => {
  assert.throws(
    () => resolveTarget({ FIREBASE_SERVICE_ACCOUNT: '{}' }, { dryRun: false, confirmLive: false }),
    /Refusing to reset live Firestore/,
  );
});

test('DR-04 resolveTarget requires credentials when --confirm-live is passed', () => {
  assert.throws(
    () => resolveTarget({}, { dryRun: false, confirmLive: true }),
    /requires FIREBASE_SERVICE_ACCOUNT/,
  );
  const ok = resolveTarget({ FIREBASE_SERVICE_ACCOUNT: '{}' }, { dryRun: false, confirmLive: true });
  assert.equal(ok.mode, 'live');
});

test('DR-05 buildCleanZoneRows resets all 10 zones with zoneId and null overrides', () => {
  const now = 1_800_000_000_000;
  const rows = buildCleanZoneRows(now);
  assert.equal(rows.length, 10);
  assert.deepEqual(rows.map((r) => r.id), ZONE_IDS);
  for (const r of rows) {
    assert.equal(r.data.zoneId, r.id);
    assert.equal(r.data.staffOverride, null);
    assert.equal(r.data.staffOverrideUntil, null);
    assert.equal(r.data.updatedAt.getTime(), now);
  }
});

test('DR-06 buildSeededStormRows creates labelled DEMO_STORM_ reports and notice matching DATA_LAYOUT', () => {
  const now = 1_800_000_000_000;
  const { reports, notices } = buildSeededStormRows(now);
  assert.equal(reports.length, 3);
  for (const r of reports) {
    assert.ok(r.id.startsWith(DEMO_STORM_PREFIX));
    assert.equal(r.data.reportId, r.id);
    assert.ok(r.data.note.includes('[SIMULATED DEMO DATA]'));
    assert.equal(r.data.fixedAt, null);
    assert.equal(r.data.photoCount, 0);
  }
  const byZone = Object.fromEntries(reports.map((r) => [r.data.zoneId, r.data]));
  assert.equal(byZone.Z7.status, 'confirmed');
  assert.equal(byZone.Z7.confirmCount, 3);
  assert.equal(byZone.Z5.status, 'confirmed');
  assert.equal(byZone.Z6.status, 'unconfirmed');
  assert.equal(byZone.Z6.confirmCount, 1);

  assert.equal(notices.length, 1);
  assert.equal(notices[0].id, `${DEMO_STORM_PREFIX}NOTICE_${Math.floor(now / 1000)}`);
  assert.equal(notices[0].data.noticeId, notices[0].id);
  assert.equal('createdBy' in notices[0].data, false);
  assert.ok(notices[0].data.textEn.includes('[SIMULATED DEMO DATA]'));
  assert.ok(notices[0].data.textMs.includes('[DATA DEMO SIMULASI]'));

  const later = buildSeededStormRows(now + 5_000);
  assert.notEqual(later.notices[0].id, notices[0].id, 'retake runs must generate a fresh noticeId');
});

test('DR-07 runDemoReset deletes report subcollections before parent reports and resets all 10 zones', async () => {
  const fake = makeFakeDeps({
    reports: { r1: { zoneId: 'Z5' } },
    'reports/r1/photos': { p1: {} },
    'reports/r1/confirmations': { u1: {} },
    'reports/r1/flags': { u2: {} },
    reports_private: { r1: { reporterUid: 'u1' } },
    notices: { n1: { textEn: 'Old' } },
    zoneWarningCooldowns: { Z1: {} },
    zoneRedAlerts: { Z5: {} },
    stats: { r1: {} },
  });

  const summary = await runDemoReset(fake.deps, { dryRun: false, seedStorm: false }, 1_800_000_000_000);
  assert.equal(summary.deletedDocs.reports, 1);
  assert.equal(summary.deletedSubdocs, 3);
  assert.equal(summary.resetZones, 10);
  assert.equal(summary.seededReports, 0);

  for (const col of COLLECTIONS_TO_CLEAR) {
    assert.equal((fake.store.get(col) || new Map()).size, 0, `${col} should be empty`);
  }
  for (const sub of REPORT_SUBCOLLECTIONS) {
    assert.equal((fake.store.get(`reports/r1/${sub}`) || new Map()).size, 0);
  }
  assert.equal(fake.store.get('zones').size, 10);

  const subDeleteIdx = fake.ops.findIndex((o) => o[0] === 'delete' && o[1] === 'reports/r1/photos');
  const parentDeleteIdx = fake.ops.findIndex((o) => o[0] === 'delete' && o[1] === 'reports' && o[2] === 'r1');
  assert.ok(subDeleteIdx >= 0 && subDeleteIdx < parentDeleteIdx, 'subcollections must be deleted before parent doc');
});

test('DR-08 runDemoReset with --seed-storm seeds 3 storm reports and 1 labelled notice', async () => {
  const fake = makeFakeDeps({ reports: { old1: {} } });
  const summary = await runDemoReset(fake.deps, { dryRun: false, seedStorm: true }, 1_800_000_000_000);
  assert.equal(summary.seededReports, 3);
  assert.equal(summary.seededNotices, 1);
  assert.equal(fake.store.get('reports').size, 3);
  assert.equal(fake.store.get('notices').size, 1);
});

test('DR-09 runDemoReset with --dry-run performs zero writes or deletes', async () => {
  const fake = makeFakeDeps(
    { reports: { r1: {} }, notices: { n1: {} } },
    [{ uid: 'u-demo', email: ALLOWED_DEMO_TEST_ACCOUNTS[0] }],
  );
  const summary = await runDemoReset(
    fake.deps,
    { dryRun: true, seedStorm: true, resetTestAccounts: true },
    1_800_000_000_000,
  );
  assert.equal(fake.ops.length, 0, 'dry-run must perform zero mutations');
  assert.equal(summary.deletedDocs.reports, 1);
  assert.equal(summary.seededReports, 3);
  assert.deepEqual(summary.deletedTestAccounts, [ALLOWED_DEMO_TEST_ACCOUNTS[0]]);
});

test('DR-10 test-account reset deletes ONLY allowlisted demo accounts and skips real team accounts', async () => {
  assert.equal(isAllowedDemoTestAccount('demo-student@siswa.um.edu.my'), true);
  assert.equal(isAllowedDemoTestAccount('DEMO-STAFF@UM.EDU.MY'), true);
  assert.equal(isAllowedDemoTestAccount('25006731@siswa.um.edu.my'), false);

  const fake = makeFakeDeps({}, [
    { uid: 'u1', email: 'demo-student@siswa.um.edu.my' },
    { uid: 'u2', email: '25006731@siswa.um.edu.my' },
    { uid: 'u3', email: 'demo-staff@um.edu.my' },
  ]);
  const summary = await runDemoReset(fake.deps, { dryRun: false, resetTestAccounts: true });
  assert.deepEqual(summary.deletedTestAccounts, [
    'demo-student@siswa.um.edu.my',
    'demo-staff@um.edu.my',
  ]);
  assert.deepEqual(summary.skippedNonDemoAccounts, ['25006731@siswa.um.edu.my']);
  assert.deepEqual(fake.users.map((u) => u.email), ['25006731@siswa.um.edu.my']);
});

test('DR-11 resolveTarget refuses --reset-test-accounts in emulator mode without FIREBASE_AUTH_EMULATOR_HOST', () => {
  assert.throws(
    () =>
      resolveTarget(
        { FIRESTORE_EMULATOR_HOST: '127.0.0.1:8080' },
        { dryRun: false, confirmLive: false, resetTestAccounts: true },
      ),
    /FIREBASE_AUTH_EMULATOR_HOST/,
  );
  const ok = resolveTarget(
    { FIRESTORE_EMULATOR_HOST: '127.0.0.1:8080', FIREBASE_AUTH_EMULATOR_HOST: '127.0.0.1:9099' },
    { dryRun: false, confirmLive: false, resetTestAccounts: true },
  );
  assert.equal(ok.mode, 'emulator');
});
