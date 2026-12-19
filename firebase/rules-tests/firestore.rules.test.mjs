import { readFileSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import assert from "node:assert/strict";
import { describe, it, before, after, beforeEach } from "node:test";
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from "@firebase/rules-unit-testing";
import {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  writeBatch,
  runTransaction,
  serverTimestamp,
  Timestamp,
} from "firebase/firestore";

const __dirname = dirname(fileURLToPath(import.meta.url));
const RULES_PATH = resolve(__dirname, "..", "..", "firestore.rules");
const PROJECT_ID = "rainready-rules-test";

const REPORTER_UID = "student-reporter-1";
const REPORTER_EMAIL = "reporter1@siswa.um.edu.my";
const STUDENT2_UID = "student-confirmer-2";
const STUDENT2_EMAIL = "confirmer2@siswa.um.edu.my";
const STUDENT3_UID = "student-confirmer-3";
const STUDENT3_EMAIL = "confirmer3@siswa.um.edu.my";
const STAFF_UID = "staff-moderator-1";
const STAFF_EMAIL = "staff1@um.edu.my";

const PR7_PUBLIC_REPORT_FIELDS = [
  "reportId",
  "zoneId",
  "category",
  "note",
  "lat",
  "lng",
  "createdAt",
  "status",
  "confirmCount",
  "photoCount",
  "flagCount",
  "fixedAt",
];

const SAMPLE_IMAGE_BASE64 =
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=";

function authedDb(testEnv, uid, email) {
  return testEnv
    .authenticatedContext(uid, {
      email,
      email_verified: true,
    })
    .firestore();
}

function buildReportData(reportId, photoCount = 1, overrides = {}) {
  return {
    reportId,
    zoneId: "Z1",
    category: "flood",
    note: "Water ankle-deep near main library",
    lat: 3.1209,
    lng: 101.6538,
    createdAt: serverTimestamp(),
    status: "unconfirmed",
    confirmCount: 1,
    photoCount,
    flagCount: 0,
    fixedAt: null,
    ...overrides,
  };
}

function buildPrivateData(reportId, uid = REPORTER_UID, email = REPORTER_EMAIL) {
  return {
    reportId,
    createdBy: uid,
    reporterEmail: email,
    createdAt: serverTimestamp(),
  };
}

function buildConfirmationData(uid) {
  return {
    userId: uid,
    createdAt: serverTimestamp(),
  };
}

function buildPhotoData(photoId) {
  return {
    photoId,
    imageBase64: SAMPLE_IMAGE_BASE64,
    widthPx: 640,
    heightPx: 480,
    createdAt: serverTimestamp(),
  };
}

function addPr7SubmissionBatch(
  db,
  reportId,
  photoCount = 3,
  { uid = REPORTER_UID, email = REPORTER_EMAIL, reportOverrides = {} } = {}
) {
  const batch = writeBatch(db);
  const reportRef = doc(db, "reports", reportId);
  batch.set(reportRef, buildReportData(reportId, photoCount, reportOverrides));
  batch.set(doc(db, "reports_private", reportId), buildPrivateData(reportId, uid, email));
  batch.set(
    doc(db, "reports", reportId, "confirmations", uid),
    buildConfirmationData(uid)
  );
  for (let i = 1; i <= photoCount; i += 1) {
    const photoId = `p${i}`;
    batch.set(
      doc(db, "reports", reportId, "photos", photoId),
      buildPhotoData(photoId)
    );
  }
  return batch;
}

async function seedStaff(testEnv) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), "admins", STAFF_UID), {
      uid: STAFF_UID,
      email: STAFF_EMAIL,
      role: "staff",
    });
  });
}

async function adminGet(testEnv, ...pathSegments) {
  let snap;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    snap = await getDoc(doc(ctx.firestore(), ...pathSegments));
  });
  return snap;
}

async function adminCount(testEnv, ...collSegments) {
  let count = 0;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const snap = await getDocs(collection(ctx.firestore(), ...collSegments));
    count = snap.size;
  });
  return count;
}

async function confirmTx(
  db,
  reportId,
  uid,
  isStaff,
  { skipConfirmationDoc = false } = {}
) {
  return runTransaction(db, async (tx) => {
    const reportRef = doc(db, "reports", reportId);
    const confirmRef = doc(db, "reports", reportId, "confirmations", uid);
    const reportSnap = await tx.get(reportRef);
    await tx.get(confirmRef);
    const currentCount = reportSnap.get("confirmCount") ?? 1;
    const currentStatus = reportSnap.get("status") ?? "unconfirmed";
    const updatedCount = currentCount + 1;
    const nextStatus = isStaff
      ? "confirmed"
      : updatedCount >= 3 && currentStatus === "unconfirmed"
        ? "confirmed"
        : currentStatus;
    if (!skipConfirmationDoc) {
      tx.set(confirmRef, buildConfirmationData(uid));
    }
    tx.update(reportRef, { confirmCount: updatedCount, status: nextStatus });
  });
}

async function flagTx(db, reportId, uid, reason = "spam") {
  return runTransaction(db, async (tx) => {
    const reportRef = doc(db, "reports", reportId);
    const flagRef = doc(db, "reports", reportId, "flags", uid);
    const reportSnap = await tx.get(reportRef);
    await tx.get(flagRef);
    const nextFlagCount = (reportSnap.get("flagCount") ?? 0) + 1;
    tx.set(flagRef, {
      userId: uid,
      reason,
      createdAt: serverTimestamp(),
    });
    tx.update(reportRef, { flagCount: nextFlagCount });
  });
}

function validModeration() {
  return {
    status: "fixed",
    fixedAt: serverTimestamp(),
    flagCount: 0,
  };
}

describe("RainReady firestore.rules", () => {
  let testEnv;

  before(async () => {
    const hostPort = process.env.FIRESTORE_EMULATOR_HOST;
    const [host, portStr] = hostPort ? hostPort.split(":") : ["127.0.0.1", "8080"];
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host,
        port: Number(portStr),
        rules: readFileSync(RULES_PATH, "utf8"),
      },
    });
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  after(async () => {
    await testEnv?.cleanup();
  });

  it("allows the valid PR #7 submission batch (report, reports_private, confirmation, 1-3 photos)", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);

    // 1-photo batch
    const batch1 = addPr7SubmissionBatch(db, "report-1-photo", 1);
    await assertSucceeds(batch1.commit());

    // 3-photo batch
    const batch3 = addPr7SubmissionBatch(db, "report-3-photos", 3);
    await assertSucceeds(batch3.commit());
  });

  it("rejects an independent reports_private ownership write without a paired public report", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const privateRef = doc(db, "reports_private", "orphan-private-1");
    await assertFails(setDoc(privateRef, buildPrivateData("orphan-private-1")));
  });

  it("rejects public report creation without the reporter's confirmation document", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const reportId = "report-no-confirmation";
    const batch = writeBatch(db);
    batch.set(doc(db, "reports", reportId), buildReportData(reportId, 1));
    batch.set(doc(db, "reports_private", reportId), buildPrivateData(reportId));
    batch.set(doc(db, "reports", reportId, "photos", "p1"), buildPhotoData("p1"));
    await assertFails(batch.commit());
  });

  it("rejects a second confirmation vote by the same reporter", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const reportId = "report-double-vote";
    await assertSucceeds(addPr7SubmissionBatch(db, reportId, 1).commit());

    // Attempt a second confirmation transaction by the same reporter
    await assertFails(
      runTransaction(db, async (tx) => {
        const reportRef = doc(db, "reports", reportId);
        const confirmRef = doc(db, "reports", reportId, "confirmations", REPORTER_UID);
        tx.set(confirmRef, buildConfirmationData(REPORTER_UID));
        tx.update(reportRef, { confirmCount: 2, status: "unconfirmed" });
      })
    );
  });

  it("rejects orphan confirmation writes (no parent report or missing +1 counter update)", async () => {
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const student2Db = authedDb(testEnv, STUDENT2_UID, STUDENT2_EMAIL);

    // Orphan confirmation for a non-existent report
    await assertFails(
      setDoc(
        doc(student2Db, "reports", "nonexistent-report", "confirmations", STUDENT2_UID),
        buildConfirmationData(STUDENT2_UID)
      )
    );

    // Create a valid report first
    const reportId = "report-orphan-confirm";
    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());

    // Orphan confirmation without paired +1 counter update on parent report
    await assertFails(
      setDoc(
        doc(student2Db, "reports", reportId, "confirmations", STUDENT2_UID),
        buildConfirmationData(STUDENT2_UID)
      )
    );
  });

  it("allows another verified UM student to confirm an existing report atomically (+1 confirmCount)", async () => {
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const student2Db = authedDb(testEnv, STUDENT2_UID, STUDENT2_EMAIL);
    const reportId = "report-second-student";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());

    await assertSucceeds(
      runTransaction(student2Db, async (tx) => {
        const reportRef = doc(student2Db, "reports", reportId);
        const confirmRef = doc(student2Db, "reports", reportId, "confirmations", STUDENT2_UID);
        tx.set(confirmRef, buildConfirmationData(STUDENT2_UID));
        tx.update(reportRef, { confirmCount: 2, status: "unconfirmed" });
      })
    );
  });

  it("prevents deleting reports_private while the public report remains, but allows atomic deletion", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const reportId = "report-delete-check";

    await assertSucceeds(addPr7SubmissionBatch(db, reportId, 1).commit());

    // Standalone deletion of reports_private must fail
    await assertFails(deleteDoc(doc(db, "reports_private", reportId)));

    // Atomic batch deleting report, reports_private, confirmation, and photo must succeed
    const deleteBatch = writeBatch(db);
    deleteBatch.delete(doc(db, "reports", reportId, "photos", "p1"));
    deleteBatch.delete(doc(db, "reports", reportId, "confirmations", REPORTER_UID));
    deleteBatch.delete(doc(db, "reports", reportId));
    deleteBatch.delete(doc(db, "reports_private", reportId));
    await assertSucceeds(deleteBatch.commit());
  });

  it("PR #7 submission uses exact public field names (1 and 3 photos)", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const expectedSorted = [...PR7_PUBLIC_REPORT_FIELDS].sort();

    assert.deepEqual(
      Object.keys(buildReportData("x", 1)).sort(),
      expectedSorted
    );

    await assertSucceeds(addPr7SubmissionBatch(db, "pr7-fields-1", 1).commit());
    await assertSucceeds(addPr7SubmissionBatch(db, "pr7-fields-3", 3).commit());

    const snap1 = await adminGet(testEnv, "reports", "pr7-fields-1");
    const snap3 = await adminGet(testEnv, "reports", "pr7-fields-3");
    assert.deepEqual(Object.keys(snap1.data()).sort(), expectedSorted);
    assert.deepEqual(Object.keys(snap3.data()).sort(), expectedSorted);
  });

  it("rejects an otherwise valid submission with an unexpected public field", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    await assertFails(
      addPr7SubmissionBatch(db, "report-extra-field", 1, {
        reportOverrides: { severity: "high" },
      }).commit()
    );
  });

  it("rejects reporter identity or image data on the public report", async () => {
    const db = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);

    await assertFails(
      addPr7SubmissionBatch(db, "report-leak-uid", 1, {
        reportOverrides: { createdBy: REPORTER_UID },
      }).commit()
    );
    await assertFails(
      addPr7SubmissionBatch(db, "report-leak-email", 1, {
        reportOverrides: { reporterEmail: REPORTER_EMAIL },
      }).commit()
    );
    await assertFails(
      addPr7SubmissionBatch(db, "report-leak-image", 1, {
        reportOverrides: { imageBase64: SAMPLE_IMAGE_BASE64 },
      }).commit()
    );
  });

  it("allows staff moderation of status, fixedAt and flagCount", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const student2Db = authedDb(testEnv, STUDENT2_UID, STUDENT2_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-mod";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertSucceeds(flagTx(student2Db, reportId, STUDENT2_UID));

    const flaggedSnap = await adminGet(testEnv, "reports", reportId);
    assert.equal(flaggedSnap.get("flagCount"), 1);

    const reportRef = doc(staffDb, "reports", reportId);
    await assertSucceeds(updateDoc(reportRef, { status: "confirmed" }));
    await assertSucceeds(updateDoc(reportRef, validModeration()));

    const fixedSnap = await adminGet(testEnv, "reports", reportId);
    assert.equal(fixedSnap.get("status"), "fixed");
    assert.equal(fixedSnap.get("flagCount"), 0);
    assert.ok(fixedSnap.get("fixedAt") instanceof Timestamp);
    assert.equal(fixedSnap.get("confirmCount"), 1);
  });

  it("rejects staff moderation that changes createdAt", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-bad-createdat";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertFails(
      updateDoc(doc(staffDb, "reports", reportId), {
        ...validModeration(),
        createdAt: Timestamp.fromMillis(Date.now() - 60000),
      })
    );
  });

  it("rejects staff moderation adding an unexpected field", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-extra-field";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertFails(
      updateDoc(doc(staffDb, "reports", reportId), {
        ...validModeration(),
        reviewedBy: STAFF_UID,
      })
    );
  });

  it("rejects staff confirmCount change without the paired confirmation", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-unpaired-count";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());

    await assertFails(
      confirmTx(staffDb, reportId, STAFF_UID, true, { skipConfirmationDoc: true })
    );
    await assertFails(
      updateDoc(doc(staffDb, "reports", reportId), {
        ...validModeration(),
        confirmCount: 5,
      })
    );
  });

  it("allows a staff confirmation transaction", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-confirm";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertSucceeds(confirmTx(staffDb, reportId, STAFF_UID, true));

    const snap = await adminGet(testEnv, "reports", reportId);
    assert.equal(snap.get("confirmCount"), 2);
    assert.equal(snap.get("status"), "confirmed");
    assert.equal(await adminCount(testEnv, "reports", reportId, "confirmations"), 2);
    const staffConfirmSnap = await adminGet(
      testEnv,
      "reports",
      reportId,
      "confirmations",
      STAFF_UID
    );
    assert.equal(staffConfirmSnap.exists(), true);
  });

  it("rejects a repeat staff vote", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-repeat";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertSucceeds(confirmTx(staffDb, reportId, STAFF_UID, true));

    await assertFails(confirmTx(staffDb, reportId, STAFF_UID, true));
    const snap = await adminGet(testEnv, "reports", reportId);
    assert.equal(snap.get("confirmCount"), 2);
  });

  it("rejects staff confirmation of a fixed report", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const reportId = "report-staff-confirm-fixed";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertSucceeds(updateDoc(doc(staffDb, "reports", reportId), validModeration()));

    await assertFails(confirmTx(staffDb, reportId, STAFF_UID, true));
  });

  it("allows a student photo flag transaction with a server timestamp", async () => {
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const student2Db = authedDb(testEnv, STUDENT2_UID, STUDENT2_EMAIL);
    const reportId = "report-student-flag";

    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());
    await assertSucceeds(flagTx(student2Db, reportId, STUDENT2_UID));

    const snap = await adminGet(testEnv, "reports", reportId);
    assert.equal(snap.get("flagCount"), 1);
  });

  it("Firestore rules smoke test: PR #7 report -> confirmations -> staff confirm -> read access", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const student2Db = authedDb(testEnv, STUDENT2_UID, STUDENT2_EMAIL);
    const student3Db = authedDb(testEnv, STUDENT3_UID, STUDENT3_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);
    const publicDb = testEnv.unauthenticatedContext().firestore();

    // (a) Reporter submits report with 1 photo
    const reportId = "smoke-report-1";
    await assertSucceeds(addPr7SubmissionBatch(reporterDb, reportId, 1).commit());

    const reportSnap1 = await adminGet(testEnv, "reports", reportId);
    const privateSnap = await adminGet(testEnv, "reports_private", reportId);
    const photoSnap = await adminGet(testEnv, "reports", reportId, "photos", "p1");
    const firstConfirmSnap = await adminGet(
      testEnv,
      "reports",
      reportId,
      "confirmations",
      REPORTER_UID
    );
    assert.equal(reportSnap1.exists(), true);
    assert.equal(reportSnap1.get("confirmCount"), 1);
    assert.equal(reportSnap1.get("status"), "unconfirmed");
    assert.equal(privateSnap.exists(), true);
    assert.equal(privateSnap.get("createdBy"), REPORTER_UID);
    assert.equal(photoSnap.exists(), true);
    assert.equal(firstConfirmSnap.exists(), true);

    // (b) Second verified UM student confirms -> count 2, still unconfirmed
    await assertSucceeds(confirmTx(student2Db, reportId, STUDENT2_UID, false));
    const reportSnap2 = await adminGet(testEnv, "reports", reportId);
    assert.equal(reportSnap2.get("confirmCount"), 2);
    assert.equal(reportSnap2.get("status"), "unconfirmed");

    // (c) Third verified UM student confirms -> count 3, becomes confirmed
    await assertSucceeds(confirmTx(student3Db, reportId, STUDENT3_UID, false));
    const reportSnap3 = await adminGet(testEnv, "reports", reportId);
    assert.equal(reportSnap3.get("confirmCount"), 3);
    assert.equal(reportSnap3.get("status"), "confirmed");

    // (d) Separate report -> staff confirms immediately with exactly 1 additional vote
    const staffReportId = "smoke-report-staff";
    await assertSucceeds(
      addPr7SubmissionBatch(reporterDb, staffReportId, 1, {
        reportOverrides: { zoneId: "Z2" },
      }).commit()
    );
    await assertSucceeds(confirmTx(staffDb, staffReportId, STAFF_UID, true));
    const staffReportSnap = await adminGet(testEnv, "reports", staffReportId);
    assert.equal(staffReportSnap.get("status"), "confirmed");
    assert.equal(staffReportSnap.get("confirmCount"), 2);
    assert.equal(
      await adminCount(testEnv, "reports", staffReportId, "confirmations"),
      2
    );

    // (e) Read rules: public reads public report only; student2 reads photo; reporter reads private
    await assertSucceeds(getDoc(doc(publicDb, "reports", reportId)));
    await assertFails(getDoc(doc(publicDb, "reports_private", reportId)));
    await assertFails(getDoc(doc(publicDb, "reports", reportId, "photos", "p1")));

    await assertFails(getDoc(doc(student2Db, "reports_private", reportId)));
    await assertSucceeds(getDoc(doc(student2Db, "reports", reportId, "photos", "p1")));

    await assertSucceeds(getDoc(doc(reporterDb, "reports_private", reportId)));
  });

  it("Staff Admin flows: notices, zone override, moderation, clear flags, delete photo/report, 14-day cleanup, and non-staff denial", async () => {
    await seedStaff(testEnv);
    const reporterDb = authedDb(testEnv, REPORTER_UID, REPORTER_EMAIL);
    const student2Db = authedDb(testEnv, STUDENT2_UID, STUDENT2_EMAIL);
    const staffDb = authedDb(testEnv, STAFF_UID, STAFF_EMAIL);

    // 1. Notices: staff can post (EN required, MY optional) and delete; student cannot
    const noticeRef = doc(staffDb, "notices", "notice-1");
    await assertSucceeds(
      setDoc(noticeRef, {
        noticeId: "notice-1",
        textEn: "Library walkway flooded",
        textMs: "",
        createdAt: serverTimestamp(),
      })
    );
    await assertFails(
      setDoc(doc(student2Db, "notices", "notice-student"), {
        noticeId: "notice-student",
        textEn: "Fake notice",
        textMs: "",
        createdAt: serverTimestamp(),
      })
    );
    await assertFails(deleteDoc(doc(student2Db, "notices", "notice-1")));
    await assertSucceeds(deleteDoc(noticeRef));

    // 2. Zone overrides: staff can set and clear; student cannot
    const zoneRef = doc(staffDb, "zones", "Z6");
    await assertSucceeds(
      setDoc(zoneRef, {
        zoneId: "Z6",
        staffOverride: "red",
        staffOverrideUntil: Timestamp.fromMillis(Date.now() + 6 * 60 * 60 * 1000),
        updatedAt: serverTimestamp(),
      })
    );
    await assertSucceeds(
      setDoc(zoneRef, {
        zoneId: "Z6",
        staffOverride: "",
        staffOverrideUntil: null,
        updatedAt: serverTimestamp(),
      })
    );
    await assertFails(
      setDoc(doc(student2Db, "zones", "Z6"), {
        zoneId: "Z6",
        staffOverride: "red",
        staffOverrideUntil: null,
        updatedAt: serverTimestamp(),
      })
    );

    // 3. Moderation: confirm, mark fixed, clear flags batch, delete single photo, atomic delete report
    const modId = "staff-admin-mod-1";
    await assertSucceeds(addPr7SubmissionBatch(reporterDb, modId, 2).commit());
    await assertSucceeds(flagTx(student2Db, modId, STUDENT2_UID));

    // Confirm (matches StaffAdminRepository.confirmReport)
    await assertSucceeds(
      updateDoc(doc(staffDb, "reports", modId), { status: "confirmed", fixedAt: null })
    );
    // Mark fixed (matches StaffAdminRepository.markReportFixed)
    await assertSucceeds(
      updateDoc(doc(staffDb, "reports", modId), { status: "fixed", fixedAt: serverTimestamp() })
    );
    // Clear flags batch (matches StaffAdminRepository.clearFlags)
    const flagsSnap = await getDocs(collection(staffDb, "reports", modId, "flags"));
    const clearBatch = writeBatch(staffDb);
    flagsSnap.forEach((d) => clearBatch.delete(d.ref));
    clearBatch.update(doc(staffDb, "reports", modId), { flagCount: 0 });
    await assertSucceeds(clearBatch.commit());
    assert.equal((await adminGet(testEnv, "reports", modId)).get("flagCount"), 0);
    assert.equal(await adminCount(testEnv, "reports", modId, "flags"), 0);

    // Delete single photo (matches StaffAdminRepository.deletePhoto)
    await assertFails(deleteDoc(doc(student2Db, "reports", modId, "photos", "p2")));
    await assertSucceeds(deleteDoc(doc(staffDb, "reports", modId, "photos", "p2")));
    assert.equal(await adminCount(testEnv, "reports", modId, "photos"), 1);

    // Atomic delete report + subcollections + reports_private (matches StaffAdminRepository.deleteReport)
    const delBatch = writeBatch(staffDb);
    (await getDocs(collection(staffDb, "reports", modId, "photos"))).forEach((d) => delBatch.delete(d.ref));
    (await getDocs(collection(staffDb, "reports", modId, "confirmations"))).forEach((d) => delBatch.delete(d.ref));
    (await getDocs(collection(staffDb, "reports", modId, "flags"))).forEach((d) => delBatch.delete(d.ref));
    delBatch.delete(doc(staffDb, "reports", modId));
    delBatch.delete(doc(staffDb, "reports_private", modId));
    await assertSucceeds(delBatch.commit());
    assert.equal((await adminGet(testEnv, "reports", modId)).exists(), false);
    assert.equal((await adminGet(testEnv, "reports_private", modId)).exists(), false);

    // 4. 14-day photo cleanup query + stats write + idempotency (matches StaffAdminRepository.runCleanupNow)
    const nowMs = Date.now();
    const dayMs = 24 * 60 * 60 * 1000;
    const oldId = "cleanup-old-15d";
    const recentId = "cleanup-recent-5d";
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const adminDb = ctx.firestore();
      await setDoc(doc(adminDb, "reports", oldId), {
        ...buildReportData(oldId, 1),
        status: "fixed",
        createdAt: Timestamp.fromMillis(nowMs - 16 * dayMs),
        fixedAt: Timestamp.fromMillis(nowMs - 15 * dayMs),
      });
      await setDoc(doc(adminDb, "reports", oldId, "photos", "p1"), {
        photoId: "p1",
        imageBase64: SAMPLE_IMAGE_BASE64,
        widthPx: 1,
        heightPx: 1,
        createdAt: Timestamp.fromMillis(nowMs - 16 * dayMs),
      });
      await setDoc(doc(adminDb, "reports", recentId), {
        ...buildReportData(recentId, 1),
        status: "confirmed",
        createdAt: Timestamp.fromMillis(nowMs - 5 * dayMs),
        fixedAt: null,
      });
      await setDoc(doc(adminDb, "reports", recentId, "photos", "p1"), {
        photoId: "p1",
        imageBase64: SAMPLE_IMAGE_BASE64,
        widthPx: 1,
        heightPx: 1,
        createdAt: Timestamp.fromMillis(nowMs - 5 * dayMs),
      });
    });

    // Non-staff cannot write stats
    await assertFails(
      setDoc(doc(student2Db, "stats", oldId), { statId: oldId, zoneId: "Z1" })
    );

    const cutoffTs = Timestamp.fromMillis(nowMs - 14 * dayMs);
    const eligibleSnap = await getDocs(
      query(collection(staffDb, "reports"), where("createdAt", "<=", cutoffTs))
    );
    assert.deepEqual(eligibleSnap.docs.map((d) => d.id), [oldId]);

    for (const d of eligibleSnap.docs) {
      const photosSnap = await getDocs(collection(staffDb, "reports", d.id, "photos"));
      assert.equal(photosSnap.size, 1);
      const batch = writeBatch(staffDb);
      photosSnap.forEach((p) => batch.delete(p.ref));
      batch.set(doc(staffDb, "stats", d.id), {
        statId: d.id,
        zoneId: d.get("zoneId"),
        category: d.get("category"),
        date: "2026-11-20",
        wasConfirmed: true,
        timeToFixMinutes: 1440,
        cleanedAt: serverTimestamp(),
      });
      await assertSucceeds(batch.commit());
    }

    // Old report photos deleted + stats created; recent report untouched
    assert.equal(await adminCount(testEnv, "reports", oldId, "photos"), 0);
    assert.equal((await adminGet(testEnv, "stats", oldId)).exists(), true);
    assert.equal(await adminCount(testEnv, "reports", recentId, "photos"), 1);

    // Second cleanup pass finds 0 photos to delete (idempotent)
    const secondPhotos = await getDocs(collection(staffDb, "reports", oldId, "photos"));
    assert.equal(secondPhotos.size, 0);
  });

it("denies signed-in user read and write on /zoneRedAlerts/{zoneId}", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await setDoc(doc(ctx.firestore(), "zoneRedAlerts", "Z6"), {
        lastAlertSentAt: serverTimestamp(),
      });
    });

    const studentDb = testEnv
      .authenticatedContext("uid_student", {
        email: "23110482@siswa.um.edu.my",
        email_verified: true,
      })
      .firestore();

    await assertFails(getDoc(doc(studentDb, "zoneRedAlerts", "Z6")));
    await assertFails(
      setDoc(doc(studentDb, "zoneRedAlerts", "Z6"), {
        lastAlertSentAt: serverTimestamp(),
      })
    );
  });
});
