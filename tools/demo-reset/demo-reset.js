'use strict';

/**
 * RainReady Demo-Data Reset CLI (between recording takes).
 *
 * Usage:
 *   # Local Firestore emulator (safe default):
 *   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node tools/demo-reset/demo-reset.js
 *   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node tools/demo-reset/demo-reset.js --seed-storm
 *
 *   # Dry-run preview (no writes):
 *   node tools/demo-reset/demo-reset.js --dry-run --seed-storm
 *
 *   # Live project (requires explicit --confirm-live + service account):
 *   node tools/demo-reset/demo-reset.js --confirm-live
 *   node tools/demo-reset/demo-reset.js --confirm-live --seed-storm --reset-test-accounts
 */

const fs = require('fs');
const {
  PROJECT_ID,
  parseArgs,
  resolveTarget,
  runDemoReset,
} = require('./demo-reset-logic');

function printHelp() {
  console.log(`RainReady Demo-Data Reset Script

Usage:
  node tools/demo-reset/demo-reset.js [options]

Options:
  --dry-run              Preview what would be deleted/reset/seeded without writing
  --seed-storm           After resetting to clean state, seed the labelled storm scenario
  --reset-test-accounts  Delete only allowlisted demo test accounts (demo-*@siswa.um.edu.my / demo-staff@um.edu.my)
  --confirm-live         Required when FIRESTORE_EMULATOR_HOST is not set (prevents accidental live wipes)
  -h, --help             Show this help message

Reminder after reset:
  On each recording phone, tap Settings -> Rain warning backup (Debug) -> Clear local dedupe.
`);
}

function initFirebaseAdmin(target) {
  const { initializeApp, cert } = require('firebase-admin/app');
  const { getFirestore } = require('firebase-admin/firestore');
  const { getAuth } = require('firebase-admin/auth');

  if (target.mode === 'emulator') {
    initializeApp({ projectId: PROJECT_ID });
  } else {
    const rawJson = (process.env.FIREBASE_SERVICE_ACCOUNT || '').trim();
    if (rawJson) {
      initializeApp({ credential: cert(JSON.parse(rawJson)), projectId: PROJECT_ID });
    } else {
      const credPath = (process.env.GOOGLE_APPLICATION_CREDENTIALS || '').trim();
      const sa = JSON.parse(fs.readFileSync(credPath, 'utf8'));
      initializeApp({ credential: cert(sa), projectId: PROJECT_ID });
    }
  }
  return { db: getFirestore(), auth: getAuth() };
}

async function main() {
  const opts = parseArgs(process.argv.slice(2));
  if (opts.help) {
    printHelp();
    return;
  }

  const target = resolveTarget(process.env, opts);
  console.log(`[demo-reset] Target mode: ${target.mode}${opts.dryRun ? ' (DRY RUN)' : ''}`);

  if (target.mode === 'dry-run-offline') {
    const noopDeps = {
      listDocIds: async () => [],
      deleteDoc: async () => {},
      setDoc: async () => {},
      listDemoUsers: async () => [],
      deleteUser: async () => {},
    };
    const summary = await runDemoReset(noopDeps, opts);
    console.log('[demo-reset] Offline dry-run preview (no emulator/credentials set):');
    console.log(JSON.stringify(summary, null, 2));
    return;
  }

  const { db, auth } = initFirebaseAdmin(target);
  const deps = {
    listDocIds: async (collectionPath) => {
      const snap = await db.collection(collectionPath).select().get();
      return snap.docs.map((d) => d.id);
    },
    deleteDoc: async (collectionPath, docId) => {
      await db.collection(collectionPath).doc(docId).delete();
    },
    setDoc: async (collectionPath, docId, data) => {
      await db.collection(collectionPath).doc(docId).set(data);
    },
    listDemoUsers: async () => {
      const users = [];
      let nextPageToken;
      do {
        const res = await auth.listUsers(1000, nextPageToken);
        for (const u of res.users) {
          users.push({ uid: u.uid, email: u.email || '' });
        }
        nextPageToken = res.pageToken;
      } while (nextPageToken);
      return users;
    },
    deleteUser: async (uid) => {
      await auth.deleteUser(uid);
    },
  };

  const summary = await runDemoReset(deps, opts);
  console.log(opts.dryRun ? '[demo-reset] Dry-run preview (no writes performed):' : '[demo-reset] Completed:');
  console.log(JSON.stringify(summary, null, 2));
  console.log(
    '[demo-reset] Next step on recording phones: Settings -> Rain warning backup (Debug) -> Clear local dedupe.',
  );
}

main().catch((err) => {
  console.error(`[demo-reset] Error: ${err.message}`);
  process.exit(1);
});
