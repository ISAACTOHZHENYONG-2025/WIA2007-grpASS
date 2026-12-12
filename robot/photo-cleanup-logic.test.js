'use strict';
// Unit tests for FR3.3 14-day photo cleanup logic. Run: node --test robot/photo-cleanup-logic.test.js
// All Firestore reads and writes here are SIMULATED (fake in-memory store). No network, no Firebase.

const test = require('node:test');
const assert = require('node:assert/strict');
const L = require('./photo-cleanup-logic');

const DAY = 24 * 60 * 60 * 1000;
const MIN = 60 * 1000;
// 10 Dec 2026, 03:00 MYT = 09 Dec 2026, 19:00 UTC
const NOW = Date.UTC(2026, 11, 9, 19, 0, 0);
const SERVER_TS = { __sentinel: 'serverTimestamp' };

// Helper to simulate a Firestore Timestamp object.
function fakeTimestamp(ms) {
  return { toMillis: () => ms };
}

// Stateful in-memory fake Firestore store mirroring reports, reports/{id}/photos, and stats/{id}.
function createFakeStore({ reports = [], photosByReport = {}, stats = {}, queryError, failListPhotos = [], failClean = [] } = {}) {
  const reportsMap = new Map(reports.map((r) => [r.reportId, { ...r }]));
  const photosMap = new Map(
    Object.entries(photosByReport).map(([id, ids]) => [id, [...ids]])
  );
  const statsMap = new Map(Object.entries(stats).map(([id, data]) => [id, { ...data }]));
  const cleanCalls = [];
  const logs = [];

  return {
    reportsMap,
    photosMap,
    statsMap,
    cleanCalls,
    logs,
    deps: {
      nowMs: NOW,
      cleanedAt: SERVER_TS,
      log: (msg) => logs.push(msg),
      listCandidateReports: async (cutoffMs) => {
        if (queryError) throw new Error(queryError);
        // Mimics Firestore `.where('createdAt', '<=', cutoffTimestamp)`
        return [...reportsMap.values()].filter((r) => {
          const created = L.toMillis(r.createdAt);
          return created !== null && created <= cutoffMs;
        });
      },
      listPhotoIds: async (reportId) => {
        if (failListPhotos.includes(reportId)) throw new Error('photos read error');
        return [...(photosMap.get(reportId) || [])];
      },
      cleanReport: async (reportId, photoIds, statData) => {
        if (failClean.includes(reportId)) throw new Error('batch commit error');
        cleanCalls.push({ reportId, photoIds: [...photoIds], statData: { ...statData } });
        const existing = photosMap.get(reportId) || [];
        const removed = new Set(photoIds);
        photosMap.set(reportId, existing.filter((id) => !removed.has(id)));
        statsMap.set(reportId, { ...statData });
      },
    },
  };
}

// ---------- 14-day eligibility & timestamp helpers ----------

test('PC-01 cleanupCutoffMillis returns exactly now - 14 days', () => {
  assert.equal(L.FOURTEEN_DAYS_MS, 14 * DAY);
  assert.equal(L.cleanupCutoffMillis(NOW), NOW - 14 * DAY);
});

test('PC-02 missing both createdAt and fixedAt is not eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(null, null, NOW), false);
  assert.equal(L.isEligibleForPhotoCleanup(undefined, '', NOW), false);
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 20 * DAY, null, NaN), false);
});

test('PC-03 unfixed report younger than 14 days is NOT eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 13 * DAY, null, NOW), false);
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 14 * DAY + 1, null, NOW), false);
});

test('PC-04 unfixed report at exact 14-day boundary IS eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 14 * DAY, null, NOW), true);
});

test('PC-05 unfixed report older than 14 days IS eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 15 * DAY, null, NOW), true);
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 30 * DAY, '', NOW), true);
});

test('PC-06 fixed report created >14d ago but fixed <14d ago is NOT eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 20 * DAY, NOW - 13 * DAY, NOW), false);
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 20 * DAY, NOW - 14 * DAY + 1, NOW), false);
});

test('PC-07 fixed report fixed exactly 14 days ago IS eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 20 * DAY, NOW - 14 * DAY, NOW), true);
});

test('PC-08 fixed report fixed >14 days ago IS eligible', () => {
  assert.equal(L.isEligibleForPhotoCleanup(NOW - 25 * DAY, NOW - 15 * DAY, NOW), true);
});

test('PC-09 toMillis handles Firestore Timestamp, Date, epoch ms, null, and empty string', () => {
  assert.equal(L.toMillis(fakeTimestamp(1700000000000)), 1700000000000);
  assert.equal(L.toMillis(new Date(1700000000000)), 1700000000000);
  assert.equal(L.toMillis(1700000000000), 1700000000000);
  assert.equal(L.toMillis(0), 0);
  assert.equal(L.toMillis(null), null);
  assert.equal(L.toMillis(undefined), null);
  assert.equal(L.toMillis(''), null);
  assert.equal(L.toMillis(NaN), null);
});

// ---------- timeToFixMinutes & MYT date formatting ----------

test('PC-10 timeToFixMinutes computes floored whole minutes or null', () => {
  assert.equal(L.timeToFixMinutes(null, 120_000), null);
  assert.equal(L.timeToFixMinutes(120_000, null), null);
  assert.equal(L.timeToFixMinutes(200_000, 100_000), null);
  assert.equal(L.timeToFixMinutes(60_000, 60_000), 0);
  assert.equal(L.timeToFixMinutes(60_000, 60_000 + 45 * MIN), 45);
  // Matches Kotlin integer division: 85 min 59 s -> 85, not 86
  assert.equal(L.timeToFixMinutes(0, 85 * MIN + 59_000), 85);
});

test('PC-11 formatDateMYT formats YYYY-MM-DD in Asia/Kuala_Lumpur across UTC midnight', () => {
  // 2026-11-20 15:59:59 UTC = 2026-11-20 23:59:59 MYT
  assert.equal(L.formatDateMYT(Date.UTC(2026, 10, 20, 15, 59, 59)), '2026-11-20');
  // 2026-11-20 16:00:00 UTC = 2026-11-21 00:00:00 MYT
  assert.equal(L.formatDateMYT(Date.UTC(2026, 10, 20, 16, 0, 0)), '2026-11-21');
  assert.equal(L.formatDateMYT(null), '');
});

// ---------- Anonymous record preservation ----------

test('PC-12 fixed report deletes photos and preserves anonymous stats record with timeToFixMinutes', async () => {
  // Created 20 Nov 2026 10:00 MYT (= 02:00 UTC), fixed 85 minutes later
  const createdMs = Date.UTC(2026, 10, 20, 2, 0, 0);
  const fixedMs = createdMs + 85 * MIN;
  const s = createFakeStore({
    reports: [
      {
        reportId: 'R_FIXED',
        zoneId: 'Z6',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(createdMs),
        fixedAt: fakeTimestamp(fixedMs),
        note: 'Water outside Main Library',
        lat: 3.1203,
        lng: 101.6543,
      },
    ],
    photosByReport: { R_FIXED: ['p1', 'p2'] },
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'cleaned');
  assert.equal(res.reportsCleaned, 1);
  assert.equal(res.photosDeleted, 2);
  assert.deepEqual(res.cleanedReportIds, ['R_FIXED']);
  // Photos are gone, parent report stays intact
  assert.deepEqual(s.photosMap.get('R_FIXED'), []);
  assert.ok(s.reportsMap.has('R_FIXED'));
  // Anonymous stats record matches StaffAdminRepository.kt & DATA_LAYOUT.md 3.9
  assert.deepEqual(s.statsMap.get('R_FIXED'), {
    statId: 'R_FIXED',
    zoneId: 'Z6',
    category: 'flood',
    date: '2026-11-20',
    wasConfirmed: true,
    timeToFixMinutes: 85,
    cleanedAt: SERVER_TS,
  });
});

test('PC-13 confirmed-but-unfixed report >14d old sets wasConfirmed=true and timeToFixMinutes=null', async () => {
  const createdMs = Date.UTC(2026, 10, 18, 17, 30, 0); // 19 Nov 2026 01:30 MYT
  const s = createFakeStore({
    reports: [
      {
        reportId: 'R_CONF_UNFIXED',
        zoneId: 'Z4',
        category: 'fallen tree',
        status: 'confirmed',
        createdAt: fakeTimestamp(createdMs),
        fixedAt: null,
      },
    ],
    photosByReport: { R_CONF_UNFIXED: ['p1'] },
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'cleaned');
  assert.equal(res.photosDeleted, 1);
  assert.deepEqual(s.statsMap.get('R_CONF_UNFIXED'), {
    statId: 'R_CONF_UNFIXED',
    zoneId: 'Z4',
    category: 'fallen tree',
    date: '2026-11-19',
    wasConfirmed: true,
    timeToFixMinutes: null,
    cleanedAt: SERVER_TS,
  });
});

test('PC-14 unconfirmed-and-unfixed report >14d old sets wasConfirmed=false and timeToFixMinutes=null', async () => {
  const createdMs = NOW - 16 * DAY;
  const s = createFakeStore({
    reports: [
      {
        reportId: 'R_UNCONF',
        zoneId: 'Z1',
        category: 'blocked drain',
        status: 'unconfirmed',
        createdAt: fakeTimestamp(createdMs),
        fixedAt: '',
      },
    ],
    photosByReport: { R_UNCONF: ['p1', 'p2', 'p3'] },
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'cleaned');
  assert.equal(res.photosDeleted, 3);
  assert.equal(s.statsMap.get('R_UNCONF').wasConfirmed, false);
  assert.equal(s.statsMap.get('R_UNCONF').timeToFixMinutes, null);
  assert.equal(s.statsMap.get('R_UNCONF').zoneId, 'Z1');
  assert.equal(s.statsMap.get('R_UNCONF').category, 'blocked drain');
});

test('PC-15 buildAnonymousStat never copies PII, notes, coordinates, or image data', () => {
  const stat = L.buildAnonymousStat({
    reportId: 'R_PRIVACY',
    zoneId: 'Z8',
    category: 'flood',
    status: 'confirmed',
    createdAt: NOW - 15 * DAY,
    fixedAt: null,
    createdBy: 'uid_secret_123',
    reporterEmail: '23110482@siswa.um.edu.my',
    note: 'Car plate ABC1234 stuck here',
    lat: 3.118,
    lng: 101.658,
    imageBase64: '/9j/4AAQSkZJRg...',
  }, SERVER_TS);

  assert.deepEqual(Object.keys(stat).sort(), [
    'category',
    'cleanedAt',
    'date',
    'statId',
    'timeToFixMinutes',
    'wasConfirmed',
    'zoneId',
  ]);
  assert.equal('createdBy' in stat, false);
  assert.equal('reporterEmail' in stat, false);
  assert.equal('note' in stat, false);
  assert.equal('lat' in stat, false);
  assert.equal('lng' in stat, false);
  assert.equal('imageBase64' in stat, false);
});

// ---------- Already-cleaned & idempotency ----------

test('PC-16 already-cleaned report (0 photos) is skipped and existing stats doc is not overwritten', async () => {
  const existingStat = {
    statId: 'R_OLD_DONE',
    zoneId: 'Z3',
    category: 'flood',
    date: '2026-11-10',
    wasConfirmed: true,
    timeToFixMinutes: 30,
    cleanedAt: '2026-11-25T00:00:00Z',
  };
  const s = createFakeStore({
    reports: [
      {
        reportId: 'R_OLD_DONE',
        zoneId: 'Z3',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(NOW - 30 * DAY),
        fixedAt: fakeTimestamp(NOW - 29 * DAY),
      },
    ],
    photosByReport: { R_OLD_DONE: [] },
    stats: { R_OLD_DONE: existingStat },
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'nothing_to_clean');
  assert.equal(res.reportsCleaned, 0);
  assert.equal(res.photosDeleted, 0);
  assert.equal(res.skippedAlreadyClean, 1);
  assert.equal(s.cleanCalls.length, 0);
  assert.deepEqual(s.statsMap.get('R_OLD_DONE'), existingStat);
});

test('PC-17 repeated runs are idempotent: second run performs zero writes', async () => {
  const s = createFakeStore({
    reports: [
      {
        reportId: 'R1',
        zoneId: 'Z2',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(NOW - 20 * DAY),
        fixedAt: fakeTimestamp(NOW - 15 * DAY),
      },
      {
        reportId: 'R2',
        zoneId: 'Z5',
        category: 'blocked drain',
        status: 'unconfirmed',
        createdAt: fakeTimestamp(NOW - 16 * DAY),
        fixedAt: null,
      },
    ],
    photosByReport: { R1: ['p1', 'p2'], R2: ['p1'] },
  });

  const run1 = await L.runPhotoCleanup(s.deps);
  assert.equal(run1.status, 'cleaned');
  assert.equal(run1.reportsCleaned, 2);
  assert.equal(run1.photosDeleted, 3);
  assert.equal(s.cleanCalls.length, 2);

  // Run again right away (or a day later)
  const run2 = await L.runPhotoCleanup({ ...s.deps, nowMs: NOW + DAY });
  assert.equal(run2.status, 'nothing_to_clean');
  assert.equal(run2.reportsCleaned, 0);
  assert.equal(run2.photosDeleted, 0);
  assert.equal(run2.skippedAlreadyClean, 2);
  assert.equal(s.cleanCalls.length, 2); // still only the 2 writes from run1
});

// ---------- Dry-run mode ----------

test('PC-18 dry_run previews eligible deletions without deleting photos or writing stats', async () => {
  const s = createFakeStore({
    reports: [
      {
        reportId: 'R_ELIGIBLE',
        zoneId: 'Z7',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(NOW - 18 * DAY),
        fixedAt: fakeTimestamp(NOW - 14 * DAY),
      },
    ],
    photosByReport: { R_ELIGIBLE: ['p1', 'p2'] },
  });

  const res = await L.runPhotoCleanup({ ...s.deps, dryRun: true });

  assert.equal(res.status, 'dry_run');
  assert.equal(res.reportsCleaned, 1);
  assert.equal(res.photosDeleted, 2);
  assert.deepEqual(res.cleanedReportIds, ['R_ELIGIBLE']);
  // Nothing actually deleted or written
  assert.equal(s.cleanCalls.length, 0);
  assert.deepEqual(s.photosMap.get('R_ELIGIBLE'), ['p1', 'p2']);
  assert.equal(s.statsMap.size, 0);
  assert.ok(s.logs.some((line) => line.startsWith('DRY RUN: R_ELIGIBLE:')));
});

// ---------- Mixed batch & failure handling ----------

test('PC-19 mixed batch cleans only eligible reports with photos and skips all others accurately', async () => {
  const s = createFakeStore({
    reports: [
      // 1. Eligible fixed (>14d past fixedAt) with 2 photos -> CLEAN
      {
        reportId: 'R_FIXED_OLD',
        zoneId: 'Z1',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(NOW - 20 * DAY),
        fixedAt: fakeTimestamp(NOW - 15 * DAY),
      },
      // 2. Fixed recently (created 20d ago, fixed 5d ago) -> SKIP (not eligible)
      {
        reportId: 'R_FIXED_RECENT',
        zoneId: 'Z2',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(NOW - 20 * DAY),
        fixedAt: fakeTimestamp(NOW - 5 * DAY),
      },
      // 3. Unfixed >14d old with 1 photo -> CLEAN
      {
        reportId: 'R_UNFIXED_OLD',
        zoneId: 'Z3',
        category: 'fallen tree',
        status: 'unconfirmed',
        createdAt: fakeTimestamp(NOW - 15 * DAY),
        fixedAt: null,
      },
      // 4. Unfixed <14d old -> NOT even returned by cutoff query
      {
        reportId: 'R_UNFIXED_NEW',
        zoneId: 'Z4',
        category: 'blocked drain',
        status: 'confirmed',
        createdAt: fakeTimestamp(NOW - 3 * DAY),
        fixedAt: null,
      },
      // 5. Eligible >14d old but already cleaned (0 photos) -> SKIP (already clean)
      {
        reportId: 'R_ALREADY_CLEAN',
        zoneId: 'Z5',
        category: 'flood',
        status: 'fixed',
        createdAt: fakeTimestamp(NOW - 25 * DAY),
        fixedAt: fakeTimestamp(NOW - 24 * DAY),
      },
    ],
    photosByReport: {
      R_FIXED_OLD: ['p1', 'p2'],
      R_FIXED_RECENT: ['p1'],
      R_UNFIXED_OLD: ['p1'],
      R_UNFIXED_NEW: ['p1', 'p2'],
      R_ALREADY_CLEAN: [],
    },
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'cleaned');
  assert.equal(res.candidatesScanned, 4); // R_UNFIXED_NEW excluded by createdAt <= cutoff query
  assert.equal(res.reportsCleaned, 2);
  assert.equal(res.photosDeleted, 3);
  assert.equal(res.skippedNotEligible, 1);
  assert.equal(res.skippedAlreadyClean, 1);
  assert.deepEqual(res.cleanedReportIds, ['R_FIXED_OLD', 'R_UNFIXED_OLD']);
  // Recently-fixed and brand-new reports still have their photos untouched
  assert.deepEqual(s.photosMap.get('R_FIXED_RECENT'), ['p1']);
  assert.deepEqual(s.photosMap.get('R_UNFIXED_NEW'), ['p1', 'p2']);
  assert.equal(s.statsMap.has('R_FIXED_RECENT'), false);
  assert.equal(s.statsMap.has('R_UNFIXED_NEW'), false);
});

test('PC-20 query failure returns status query_failure and performs zero writes', async () => {
  const s = createFakeStore({ queryError: 'Firestore unavailable' });
  const res = await L.runPhotoCleanup(s.deps);
  assert.equal(res.status, 'query_failure');
  assert.equal(res.reportsCleaned, 0);
  assert.equal(s.cleanCalls.length, 0);
});

test('PC-21 per-report photo list failure continues other reports and returns partial_failure', async () => {
  const s = createFakeStore({
    reports: [
      { reportId: 'R_BAD', zoneId: 'Z1', category: 'flood', status: 'unconfirmed', createdAt: NOW - 16 * DAY, fixedAt: null },
      { reportId: 'R_OK', zoneId: 'Z2', category: 'flood', status: 'confirmed', createdAt: NOW - 16 * DAY, fixedAt: null },
    ],
    photosByReport: { R_BAD: ['p1'], R_OK: ['p1'] },
    failListPhotos: ['R_BAD'],
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'partial_failure');
  assert.equal(res.reportsCleaned, 1);
  assert.deepEqual(res.cleanedReportIds, ['R_OK']);
  assert.deepEqual(res.failed, [{ reportId: 'R_BAD', reason: 'list photos failed' }]);
});

test('PC-22 per-report batch commit failure continues other reports and returns partial_failure', async () => {
  const s = createFakeStore({
    reports: [
      { reportId: 'R_FAIL_WRITE', zoneId: 'Z1', category: 'flood', status: 'fixed', createdAt: NOW - 20 * DAY, fixedAt: NOW - 15 * DAY },
      { reportId: 'R_GOOD', zoneId: 'Z2', category: 'flood', status: 'fixed', createdAt: NOW - 20 * DAY, fixedAt: NOW - 15 * DAY },
    ],
    photosByReport: { R_FAIL_WRITE: ['p1'], R_GOOD: ['p1', 'p2'] },
    failClean: ['R_FAIL_WRITE'],
  });

  const res = await L.runPhotoCleanup(s.deps);

  assert.equal(res.status, 'partial_failure');
  assert.equal(res.reportsCleaned, 1);
  assert.equal(res.photosDeleted, 2);
  assert.deepEqual(res.cleanedReportIds, ['R_GOOD']);
  assert.deepEqual(res.failed, [{ reportId: 'R_FAIL_WRITE', reason: 'cleanup write failed' }]);
  // Failed report retains its photos and does not get a bogus stats row
  assert.deepEqual(s.photosMap.get('R_FAIL_WRITE'), ['p1']);
  assert.equal(s.statsMap.has('R_FAIL_WRITE'), false);
});

test('PC-23 empty candidate list in live mode returns nothing_to_clean with zero failures', async () => {
  const s = createFakeStore();
  const res = await L.runPhotoCleanup(s.deps);
  assert.equal(res.status, 'nothing_to_clean');
  assert.equal(res.candidatesScanned, 0);
  assert.equal(res.failed.length, 0);
});
