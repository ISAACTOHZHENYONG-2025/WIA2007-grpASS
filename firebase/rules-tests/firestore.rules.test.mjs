import { readFileSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import { describe, it, before, after, beforeEach } from "node:test";
import {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} from "@firebase/rules-unit-testing";
import {
  doc,
  setDoc,
  deleteDoc,
  writeBatch,
  runTransaction,
  serverTimestamp,
} from "firebase/firestore";

const __dirname = dirname(fileURLToPath(import.meta.url));
const RULES_PATH = resolve(__dirname, "..", "..", "firestore.rules");
const PROJECT_ID = "rainready-rules-test";

const REPORTER_UID = "student-reporter-1";
const REPORTER_EMAIL = "reporter1@siswa.um.edu.my";
const STUDENT2_UID = "student-confirmer-2";
const STUDENT2_EMAIL = "confirmer2@siswa.um.edu.my";

function authedDb(testEnv, uid, email) {
  return testEnv
    .authenticatedContext(uid, {
      email,
      email_verified: true,
    })
    .firestore();
}

function buildReportData(reportId, photoCount = 1) {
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
    imageBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
    widthPx: 640,
    heightPx: 480,
    createdAt: serverTimestamp(),
  };
}

function addPr7SubmissionBatch(db, reportId, photoCount = 3, uid = REPORTER_UID, email = REPORTER_EMAIL) {
  const batch = writeBatch(db);
  const reportRef = doc(db, "reports", reportId);
  batch.set(reportRef, buildReportData(reportId, photoCount));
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
});
