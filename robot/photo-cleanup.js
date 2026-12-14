'use strict';
// FR3.3 scheduled 14-day photo cleanup job:
// Queries Firestore `reports` with `createdAt <= now - 14 days`, filters by 14-day eligibility
// (`fixedAt` if fixed, otherwise `createdAt`), deletes `reports/{id}/photos/*`, and writes the
// anonymous summary to `stats/{id}` atomically — matching `StaffAdminRepository.kt`.
//
// Runs in GitHub Actions. Needs secret FIREBASE_SERVICE_ACCOUNT (never printed).
//
// Optional env:
//   DRY_RUN=true                  read-only preview: log eligible reports/photos, no deletes or writes
//   FIRESTORE_EMULATOR_HOST       local emulator testing only (when FIREBASE_SERVICE_ACCOUNT is omitted)
//   FIREBASE_PROJECT_ID           project ID when using FIRESTORE_EMULATOR_HOST (default: rainready-app)

// firebase-admin 14 uses the modular API only.
const { initializeApp, cert } = require('firebase-admin/app');
const { getFirestore, FieldValue, Timestamp } = require('firebase-admin/firestore');
const logic = require('./photo-cleanup-logic');

const MAX_PHOTOS_PER_BATCH = 499; // Firestore WriteBatch limit is 500 ops (+1 for stats/{id})

function log(msg) {
  console.log(msg);
}

function parseDryRun(value) {
  return String(value || '').trim().toLowerCase() === 'true';
}

function initFirestore() {
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  const emulatorHost = (process.env.FIRESTORE_EMULATOR_HOST || '').trim();

  if (raw) {
    let creds;
    try {
      creds = JSON.parse(raw);
    } catch (e) {
      throw new Error('FIREBASE_SERVICE_ACCOUNT is not valid JSON.');
    }
    initializeApp({ credential: cert(creds) });
    log(`Project: ${creds.project_id}${emulatorHost ? ` (Firestore emulator at ${emulatorHost})` : ''}`);
    return getFirestore();
  }

  if (emulatorHost) {
    const projectId = (process.env.FIREBASE_PROJECT_ID || 'rainready-app').trim();
    initializeApp({ projectId });
    log(`Project: ${projectId} (Firestore emulator at ${emulatorHost})`);
    return getFirestore();
  }

  throw new Error('Secret FIREBASE_SERVICE_ACCOUNT is missing or empty.');
}

function createFirestoreDeps(db) {
  return {
    cleanedAt: FieldValue.serverTimestamp(),

    listCandidateReports: async (cutoffMs) => {
      const cutoffTimestamp = Timestamp.fromMillis(cutoffMs);
      // Select only the fields needed for eligibility and anonymous stats (never note/lat/lng).
      const snap = await db
        .collection('reports')
        .where('createdAt', '<=', cutoffTimestamp)
        .select('zoneId', 'category', 'status', 'createdAt', 'fixedAt')
        .get();

      return snap.docs.map((doc) => {
        const data = doc.data() || {};
        return {
          reportId: doc.id,
          zoneId: data.zoneId,
          category: data.category,
          status: data.status,
          createdAt: data.createdAt,
          fixedAt: data.fixedAt,
        };
      });
    },

    listPhotoIds: async (reportId) => {
      // Empty select() returns document IDs without downloading ~100 KB base64 image payloads.
      const snap = await db
        .collection('reports')
        .doc(reportId)
        .collection('photos')
        .select()
        .get();
      return snap.docs.map((doc) => doc.id).sort();
    },

    cleanReport: async (reportId, photoIds, statData) => {
      const reportRef = db.collection('reports').doc(reportId);
      const photosCol = reportRef.collection('photos');
      const statRef = db.collection('stats').doc(reportId);

      // Normal reports have 1-3 photos (p1..p3), committing atomically in a single WriteBatch.
      // Chunking guards against any unexpected >499 photo count while writing stats on the final batch.
      for (let i = 0; i < photoIds.length; i += MAX_PHOTOS_PER_BATCH) {
        const chunk = photoIds.slice(i, i + MAX_PHOTOS_PER_BATCH);
        const isLastChunk = i + MAX_PHOTOS_PER_BATCH >= photoIds.length;
        const batch = db.batch();
        for (const photoId of chunk) {
          batch.delete(photosCol.doc(photoId));
        }
        if (isLastChunk) {
          batch.set(statRef, statData);
        }
        await batch.commit();
      }
    },
  };
}

async function main() {
  const nowMs = Date.now();
  const dryRun = parseDryRun(process.env.DRY_RUN);
  const cutoffMs = logic.cleanupCutoffMillis(nowMs);

  log(`Run at: ${new Date(nowMs).toISOString()} (UTC) = ${logic.myt(nowMs)}`);
  log(`14-day cutoff: ${new Date(cutoffMs).toISOString()} (UTC) = ${logic.myt(cutoffMs)}`);
  log(`Mode: ${dryRun ? 'DRY RUN (read-only preview)' : 'LIVE (deletes expired photos & writes stats)'}`);

  const db = initFirestore();
  const firestoreDeps = createFirestoreDeps(db);

  const result = await logic.runPhotoCleanup({
    ...firestoreDeps,
    nowMs,
    log,
    dryRun,
  });

  log(
    `RESULT: ${result.status} | scanned ${result.candidatesScanned} | ` +
    `${dryRun ? 'wouldClean' : 'cleaned'} ${result.reportsCleaned} | ` +
    `${dryRun ? 'wouldDeletePhotos' : 'photosDeleted'} ${result.photosDeleted} | ` +
    `skippedNotEligible ${result.skippedNotEligible} | ` +
    `skippedAlreadyClean ${result.skippedAlreadyClean} | ` +
    `failed ${result.failed.length}`
  );

  if (['query_failure', 'partial_failure'].includes(result.status)) {
    process.exitCode = 1; // red run so failures are visible
  }
}

if (require.main === module) {
  main().catch((err) => {
    console.error('FAILED:', err.message);
    process.exit(1);
  });
}

module.exports = { parseDryRun, createFirestoreDeps };
