'use strict';

/**
 * Pure, network-free logic for the RainReady demo-data reset script.
 *
 * Resets Firestore collections between video recording takes and optionally seeds
 * the labelled scripted storm scenario (`--seed-storm`) or resets allowlisted demo
 * test accounts (`--reset-test-accounts`).
 */

const PROJECT_ID = 'rainready-app';
const MINUTE_MS = 60 * 1000;

const ZONE_IDS = ['Z1', 'Z2', 'Z3', 'Z4', 'Z5', 'Z6', 'Z7', 'Z8', 'Z9', 'Z10'];

/** Subcollections nested under each `reports/{reportId}` document (DATA_LAYOUT 3.2). */
const REPORT_SUBCOLLECTIONS = ['photos', 'confirmations', 'flags'];

/** Top-level collections wiped during a demo reset (zones are reset in place, not deleted). */
const COLLECTIONS_TO_CLEAR = [
  'reports',
  'reports_private',
  'notices',
  'zoneWarningCooldowns',
  'zoneRedAlerts',
  'stats',
];

/**
 * Explicit allowlist of disposable demo test accounts. Real team or student accounts
 * are NEVER touched even when `--reset-test-accounts` is passed.
 */
const ALLOWED_DEMO_TEST_ACCOUNTS = Object.freeze([
  'demo-student@siswa.um.edu.my',
  'demo-student2@siswa.um.edu.my',
  'demo-student3@siswa.um.edu.my',
  'demo-staff@um.edu.my',
]);

const DEMO_STORM_PREFIX = 'DEMO_STORM_';

function parseArgs(argv) {
  const flags = new Set(argv);
  const unknown = argv.filter(
    (a) =>
      ![
        '--dry-run',
        '--seed-storm',
        '--reset-test-accounts',
        '--confirm-live',
        '--help',
        '-h',
      ].includes(a),
  );
  if (unknown.length > 0) {
    throw new Error(`Unknown argument(s): ${unknown.join(', ')}. Use --help for usage.`);
  }
  return {
    help: flags.has('--help') || flags.has('-h'),
    dryRun: flags.has('--dry-run'),
    seedStorm: flags.has('--seed-storm'),
    resetTestAccounts: flags.has('--reset-test-accounts'),
    confirmLive: flags.has('--confirm-live'),
  };
}

/**
 * Resolves the target mode and enforces the live-project safety guard:
 * - Local emulator (`FIRESTORE_EMULATOR_HOST` set) is always allowed.
 * - Live project (`rainready-app`) requires explicit `--confirm-live` AND credentials.
 */
function resolveTarget(env, opts) {
  const emulatorHost = (env.FIRESTORE_EMULATOR_HOST || '').trim();
  if (emulatorHost) {
    if (opts.resetTestAccounts && !(env.FIREBASE_AUTH_EMULATOR_HOST || '').trim()) {
      throw new Error(
        'Refusing --reset-test-accounts in emulator mode without FIREBASE_AUTH_EMULATOR_HOST. ' +
          'Set FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 so Auth does not target the live project.',
      );
    }
    return { mode: 'emulator', emulatorHost };
  }
  if (opts.dryRun) {
    const hasCreds = Boolean(
      (env.FIREBASE_SERVICE_ACCOUNT || '').trim() ||
        (env.GOOGLE_APPLICATION_CREDENTIALS || '').trim(),
    );
    return { mode: hasCreds ? 'live' : 'dry-run-offline', emulatorHost: null };
  }
  if (!opts.confirmLive) {
    throw new Error(
      'Refusing to reset live Firestore without --confirm-live. ' +
        'Set FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 for the local emulator, or pass --confirm-live intentionally.',
    );
  }
  const hasCreds = Boolean(
    (env.FIREBASE_SERVICE_ACCOUNT || '').trim() ||
      (env.GOOGLE_APPLICATION_CREDENTIALS || '').trim(),
  );
  if (!hasCreds) {
    throw new Error(
      'Live reset requires FIREBASE_SERVICE_ACCOUNT (JSON) or GOOGLE_APPLICATION_CREDENTIALS (path).',
    );
  }
  return { mode: 'live', emulatorHost: null };
}

/** Clean baseline rows for `zones/Z1..Z10` (DATA_LAYOUT 3.1). */
function buildCleanZoneRows(nowMs) {
  const now = new Date(nowMs);
  return ZONE_IDS.map((zoneId) => ({
    id: zoneId,
    data: {
      zoneId,
      staffOverride: null,
      staffOverrideUntil: null,
      updatedAt: now,
    },
  }));
}

/**
 * Builds the clearly labelled scripted storm scenario matching `DemoStormScenario.kt`
 * and `ZoneRulesRepository.sampleInputs`:
 * - Z7 (Engineering): confirmed flood (3/3 -> Red)
 * - Z5 (Science & APM): confirmed fallen tree (3/3 -> Red)
 * - Z6 (Main Library & DTC): unconfirmed flood (1/3 -> Grey pin; yellow comes from forecast)
 * - Official notice clearly prefixed with `[SIMULATED DEMO DATA]`
 */
function buildSeededStormRows(nowMs) {
  const reports = [
    {
      id: `${DEMO_STORM_PREFIX}Z7_FLOOD`,
      data: {
        reportId: `${DEMO_STORM_PREFIX}Z7_FLOOD`,
        zoneId: 'Z7',
        category: 'flood',
        note: '[SIMULATED DEMO DATA] Ankle-deep water outside Engineering main walkway.',
        lat: 3.1185,
        lng: 101.6552,
        createdAt: new Date(nowMs - 25 * MINUTE_MS),
        status: 'confirmed',
        confirmCount: 3,
        photoCount: 0,
        flagCount: 0,
        fixedAt: null,
      },
    },
    {
      id: `${DEMO_STORM_PREFIX}Z5_TREE`,
      data: {
        reportId: `${DEMO_STORM_PREFIX}Z5_TREE`,
        zoneId: 'Z5',
        category: 'fallen tree',
        note: '[SIMULATED DEMO DATA] Fallen branch blocking the Science–APM footpath.',
        lat: 3.1246,
        lng: 101.6525,
        createdAt: new Date(nowMs - 40 * MINUTE_MS),
        status: 'confirmed',
        confirmCount: 3,
        photoCount: 0,
        flagCount: 0,
        fixedAt: null,
      },
    },
    {
      id: `${DEMO_STORM_PREFIX}Z6_UNCONFIRMED`,
      data: {
        reportId: `${DEMO_STORM_PREFIX}Z6_UNCONFIRMED`,
        zoneId: 'Z6',
        category: 'flood',
        note: '[SIMULATED DEMO DATA] Pooling water near Main Library steps (1/3 unconfirmed).',
        lat: 3.1208,
        lng: 101.6537,
        createdAt: new Date(nowMs - 10 * MINUTE_MS),
        status: 'unconfirmed',
        confirmCount: 1,
        photoCount: 0,
        flagCount: 0,
        fixedAt: null,
      },
    },
  ];

  const noticeId = `${DEMO_STORM_PREFIX}NOTICE_${Math.floor(nowMs / 1000)}`;
  const notices = [
    {
      id: noticeId,
      data: {
        noticeId,
        textEn:
          '[SIMULATED DEMO DATA] Scripted storm scenario active. Avoid flooded low-lying paths near Engineering (Z7) and Science/APM (Z5).',
        textMs:
          '[DATA DEMO SIMULASI] Senario ribut terkawal aktif. Elakkan laluan rendah yang banjir berhampiran Kejuruteraan (Z7) dan Sains/APM (Z5).',
        createdAt: new Date(nowMs - 5 * MINUTE_MS),
      },
    },
  ];

  return { reports, notices };
}

function isAllowedDemoTestAccount(email) {
  if (typeof email !== 'string') return false;
  return ALLOWED_DEMO_TEST_ACCOUNTS.includes(email.trim().toLowerCase());
}

/**
 * Orchestrates the demo-data reset against injected `deps` (real Firestore/Auth or fakes in tests).
 *
 * Required `deps`:
 * - listDocIds(collectionPath): Promise<string[]>
 * - deleteDoc(collectionPath, docId): Promise<void>
 * - setDoc(collectionPath, docId, data): Promise<void>
 * Optional `deps` (used when `opts.resetTestAccounts` is true):
 * - listDemoUsers(): Promise<Array<{ uid: string, email: string }>>
 * - deleteUser(uid): Promise<void>
 */
async function runDemoReset(deps, opts = {}, nowMs = Date.now()) {
  const dryRun = Boolean(opts.dryRun);
  const seedStorm = Boolean(opts.seedStorm);
  const resetTestAccounts = Boolean(opts.resetTestAccounts);

  const summary = {
    dryRun,
    seedStorm,
    resetTestAccounts,
    deletedDocs: {},
    deletedSubdocs: 0,
    resetZones: ZONE_IDS.length,
    seededReports: 0,
    seededNotices: 0,
    deletedTestAccounts: [],
    skippedNonDemoAccounts: [],
  };

  for (const col of COLLECTIONS_TO_CLEAR) {
    const ids = await deps.listDocIds(col);
    summary.deletedDocs[col] = ids.length;

    for (const id of ids) {
      if (col === 'reports') {
        for (const sub of REPORT_SUBCOLLECTIONS) {
          const subPath = `reports/${id}/${sub}`;
          const subIds = await deps.listDocIds(subPath);
          summary.deletedSubdocs += subIds.length;
          if (!dryRun) {
            for (const subId of subIds) {
              await deps.deleteDoc(subPath, subId);
            }
          }
        }
      }
      if (!dryRun) {
        await deps.deleteDoc(col, id);
      }
    }
  }

  const cleanZones = buildCleanZoneRows(nowMs);
  if (!dryRun) {
    for (const z of cleanZones) {
      await deps.setDoc('zones', z.id, z.data);
    }
  }

  if (seedStorm) {
    const seeded = buildSeededStormRows(nowMs);
    summary.seededReports = seeded.reports.length;
    summary.seededNotices = seeded.notices.length;
    if (!dryRun) {
      for (const r of seeded.reports) {
        await deps.setDoc('reports', r.id, r.data);
      }
      for (const n of seeded.notices) {
        await deps.setDoc('notices', n.id, n.data);
      }
    }
  }

  if (resetTestAccounts && deps.listDemoUsers) {
    const users = await deps.listDemoUsers();
    for (const u of users) {
      if (isAllowedDemoTestAccount(u.email)) {
        summary.deletedTestAccounts.push(u.email);
        if (!dryRun && deps.deleteUser) {
          await deps.deleteUser(u.uid);
        }
      } else {
        summary.skippedNonDemoAccounts.push(u.email || u.uid);
      }
    }
  }

  return summary;
}

module.exports = {
  PROJECT_ID,
  ZONE_IDS,
  REPORT_SUBCOLLECTIONS,
  COLLECTIONS_TO_CLEAR,
  ALLOWED_DEMO_TEST_ACCOUNTS,
  DEMO_STORM_PREFIX,
  parseArgs,
  resolveTarget,
  buildCleanZoneRows,
  buildSeededStormRows,
  isAllowedDemoTestAccount,
  runDemoReset,
};
