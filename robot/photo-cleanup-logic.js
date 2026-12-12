'use strict';
// FR3.3 14-day photo cleanup logic (no Firebase or network imports, so it can be unit tested directly).
//
// Parity contract with app/src/main/java/my/edu/um/rainready/data/StaffAdminRepository.kt
// (StaffAdminRules + runCleanupNow) and docs/DATA_LAYOUT.md Sections 3.2, 3.4, 3.9:
//  - Photos live in Firestore subcollection `reports/{reportId}/photos/{photoId}` (Spark plan; no Cloud Storage).
//  - Eligibility: remove photos 14 days after `fixedAt` if the report was fixed,
//    or 14 days after `createdAt` if never fixed (reference <= nowMs - 14 days).
//  - Idempotency: reports whose `photos` subcollection is already empty are skipped without
//    overwriting existing `stats/{reportId}` records.
//  - Anonymous record preserved in `stats/{reportId}` with ONLY:
//      statId, zoneId, category, date (YYYY-MM-DD in Asia/Kuala_Lumpur),
//      wasConfirmed (status === 'confirmed' || status === 'fixed'),
//      timeToFixMinutes (floored whole minutes from createdAt to fixedAt, or null),
//      and cleanedAt (server timestamp when provided by the Firestore adapter).
//  - Parent `reports/{reportId}` is not modified or deleted; no PII fields are ever copied to `stats`.

const FOURTEEN_DAYS_MS = 14 * 24 * 60 * 60 * 1000;
const MINUTE_MS = 60 * 1000;
const MALAYSIA_TIMEZONE = 'Asia/Kuala_Lumpur';

/** Cutoff epoch ms for 14-day photo cleanup (matches StaffAdminRules.cleanupCutoffMillis). */
function cleanupCutoffMillis(nowMs) {
  return nowMs - FOURTEEN_DAYS_MS;
}

/**
 * Normalizes a Firestore Timestamp, Date, finite epoch ms number, or empty value to epoch ms or null.
 * Treats null, undefined, and empty string "" (allowed by firestore.rules for fixedAt) as null.
 */
function toMillis(value) {
  if (value === null || value === undefined || value === '') return null;
  if (typeof value === 'number') {
    return Number.isFinite(value) ? value : null;
  }
  if (value instanceof Date) {
    const t = value.getTime();
    return Number.isFinite(t) ? t : null;
  }
  if (typeof value === 'object' && typeof value.toMillis === 'function') {
    const t = value.toMillis();
    return typeof t === 'number' && Number.isFinite(t) ? t : null;
  }
  return null;
}

/**
 * FR3.3 eligibility rule (matches StaffAdminRules.isEligibleForPhotoCleanup):
 * Eligible when 14 days have elapsed since `fixedAt`, or since `createdAt` if never fixed.
 */
function isEligibleForPhotoCleanup(createdAtMs, fixedAtMs, nowMs) {
  if (typeof nowMs !== 'number' || !Number.isFinite(nowMs)) return false;
  const cutoff = cleanupCutoffMillis(nowMs);
  const created = toMillis(createdAtMs);
  const fixed = toMillis(fixedAtMs);
  const reference = fixed !== null ? fixed : created;
  if (reference === null) return false;
  return reference <= cutoff;
}

/**
 * Anonymous time-to-fix metric in whole minutes (matches StaffAdminRules.timeToFixMinutes).
 * Returns null if either timestamp is missing or fixedAt precedes createdAt.
 */
function timeToFixMinutes(createdAtMs, fixedAtMs) {
  const created = toMillis(createdAtMs);
  const fixed = toMillis(fixedAtMs);
  if (created === null || fixed === null || fixed < created) return null;
  return Math.floor((fixed - created) / MINUTE_MS);
}

/** Formats epoch ms as YYYY-MM-DD in Asia/Kuala_Lumpur (matches StaffAdminRepository.kt). */
function formatDateMYT(ms) {
  const epoch = toMillis(ms);
  if (epoch === null) return '';
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: MALAYSIA_TIMEZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date(epoch));
  const year = parts.find((p) => p.type === 'year').value;
  const month = parts.find((p) => p.type === 'month').value;
  const day = parts.find((p) => p.type === 'day').value;
  return `${year}-${month}-${day}`;
}

/** Human-readable timestamp in Malaysia time for workflow logs. */
function myt(ms) {
  return new Date(ms).toLocaleString('en-GB', {
    timeZone: MALAYSIA_TIMEZONE,
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }) + ' MYT';
}

/**
 * Builds the anonymous `stats/{statId}` payload for an eligible report.
 * Only anonymous fields from DATA_LAYOUT.md Section 3.9 + StaffAdminRepository.kt are included;
 * reporter identity, notes, coordinates, and photo data are never copied.
 */
function buildAnonymousStat(report, cleanedAt) {
  const createdMs = toMillis(report.createdAt);
  const fixedMs = toMillis(report.fixedAt);
  const status = typeof report.status === 'string' && report.status.length > 0
    ? report.status
    : 'unconfirmed';

  const stat = {
    statId: String(report.reportId),
    zoneId: typeof report.zoneId === 'string' ? report.zoneId : '',
    category: typeof report.category === 'string' ? report.category : '',
    date: formatDateMYT(createdMs),
    wasConfirmed: status === 'confirmed' || status === 'fixed',
    timeToFixMinutes: timeToFixMinutes(createdMs, fixedMs),
  };
  if (cleanedAt !== undefined) {
    stat.cleanedAt = cleanedAt;
  }
  return stat;
}

// deps:
//   listCandidateReports(cutoffMs) -> Promise<Array<{ reportId, zoneId, category, status, createdAt, fixedAt }>>
//   listPhotoIds(reportId)         -> Promise<string[]>
//   cleanReport(reportId, photoIds, statData) -> Promise<void>
//   nowMs                          -> number (epoch ms)
//   log                            -> (msg: string) => void
//   dryRun (optional)              -> boolean (default false): log only, no deletes or stats writes
//   cleanedAt (optional)           -> server timestamp sentinel attached to statData.cleanedAt
async function runPhotoCleanup(deps) {
  const { listCandidateReports, listPhotoIds, cleanReport, nowMs, log } = deps;
  const dryRun = Boolean(deps.dryRun);
  const cutoffMs = cleanupCutoffMillis(nowMs);

  const result = {
    status: '',
    cutoffMs,
    candidatesScanned: 0,
    reportsCleaned: 0,
    photosDeleted: 0,
    skippedNotEligible: 0,
    skippedAlreadyClean: 0,
    cleanedReportIds: [],
    failed: [],
  };

  let candidates;
  try {
    candidates = await listCandidateReports(cutoffMs);
  } catch (err) {
    log(`Candidate report query failed: ${err.message}`);
    result.status = 'query_failure';
    return result;
  }

  result.candidatesScanned = candidates.length;
  log(`Candidates with createdAt <= cutoff (${myt(cutoffMs)}): ${candidates.length}`);

  for (const report of candidates) {
    const reportId = String(report.reportId);
    const createdMs = toMillis(report.createdAt);
    const fixedMs = toMillis(report.fixedAt);

    if (!isEligibleForPhotoCleanup(createdMs, fixedMs, nowMs)) {
      result.skippedNotEligible += 1;
      if (fixedMs !== null) {
        log(`${reportId}: skipped, fixed ${myt(fixedMs)} (less than 14 days ago).`);
      } else if (createdMs !== null) {
        log(`${reportId}: skipped, created ${myt(createdMs)} (less than 14 days ago).`);
      } else {
        log(`${reportId}: skipped, missing createdAt and fixedAt timestamps.`);
      }
      continue;
    }

    let photoIds;
    try {
      photoIds = await listPhotoIds(reportId);
    } catch (err) {
      log(`${reportId}: could not list photos (${err.message}). Skipped.`);
      result.failed.push({ reportId, reason: 'list photos failed' });
      continue;
    }

    if (!Array.isArray(photoIds) || photoIds.length === 0) {
      result.skippedAlreadyClean += 1;
      log(`${reportId}: already clean (0 photos stored). Skipped.`);
      continue;
    }

    const statData = buildAnonymousStat(report, deps.cleanedAt);

    if (dryRun) {
      log(
        `DRY RUN: ${reportId}: would delete ${photoIds.length} photo(s) [${photoIds.join(', ')}] ` +
        `and write stats/${reportId} (zone=${statData.zoneId}, category=${statData.category}, ` +
        `date=${statData.date}, wasConfirmed=${statData.wasConfirmed}, timeToFixMinutes=${statData.timeToFixMinutes}).`
      );
      result.reportsCleaned += 1;
      result.photosDeleted += photoIds.length;
      result.cleanedReportIds.push(reportId);
      continue;
    }

    try {
      await cleanReport(reportId, photoIds, statData);
      result.reportsCleaned += 1;
      result.photosDeleted += photoIds.length;
      result.cleanedReportIds.push(reportId);
      log(
        `${reportId}: deleted ${photoIds.length} photo(s) [${photoIds.join(', ')}] ` +
        `and saved stats/${reportId} (zone=${statData.zoneId}, date=${statData.date}, ` +
        `wasConfirmed=${statData.wasConfirmed}, timeToFixMinutes=${statData.timeToFixMinutes}).`
      );
    } catch (err) {
      log(`${reportId}: cleanup batch failed (${err.message}).`);
      result.failed.push({ reportId, reason: 'cleanup write failed' });
    }
  }

  if (result.failed.length > 0) {
    result.status = 'partial_failure';
  } else if (dryRun) {
    result.status = 'dry_run';
  } else if (result.reportsCleaned > 0) {
    result.status = 'cleaned';
  } else {
    result.status = 'nothing_to_clean';
  }

  return result;
}

module.exports = {
  FOURTEEN_DAYS_MS,
  MINUTE_MS,
  MALAYSIA_TIMEZONE,
  cleanupCutoffMillis,
  toMillis,
  isEligibleForPhotoCleanup,
  timeToFixMinutes,
  formatDateMYT,
  myt,
  buildAnonymousStat,
  runPhotoCleanup,
};
