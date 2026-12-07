const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_judge_123";
const BOB_UID = "bob_judge_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCasePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    fileNumber: "31513",
    ethiopianDate: "16/03/2019 ዓ.ም",
    caseType: "DIRECT",
    judgesText: "ኑህ መሀመድ",
    plaintiffLabel: "የከሳሽ ክስ ማጠቃለያ",
    defendantLabel: "የተከሳሽ መልስ ማጠቃለያ",
    judgeDirection: "ጭብጡ በውል መሰረዝ ላይ ያተኩር",
    step1ExtractionText: "የፍሬ ነገር ማጠቃለያ እና ጭብጥ",
    draftText: "የሐረሪ ክልል ከፍተኛ ፍርድ ቤት ውሳኔ...",
    grade: "EXCELLENT",
    chatHistory: [
      { role: "user", content: "ተጨማሪ ማብራሪያ ጨምር", timestampMs: Date.now() - 2000 },
      { role: "model", content: "ተካቷል", timestampMs: Date.now() - 1000 },
    ],
    archived: true,
    styleReference: true,
    sourceFormat: "WORKSPACE",
    localUpdatedAtMs: Date.now(),
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write judicial cases", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("cases").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cases")
      .doc("case-101")
      .set(validCasePayload(ALICE_UID))
  );
});

test("Owner can create, read, list, partial update, and delete valid judicial case", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const caseRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cases")
    .doc("case-uuid-101");

  await assertSucceeds(caseRef.set(validCasePayload(ALICE_UID)));
  await assertSucceeds(caseRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cases").get()
  );

  await assertSucceeds(
    caseRef.update({
      draftText: "የተሻሻለ የውሳኔ ረቂቅ...",
      caseType: "DECREE",
      grade: "BAD",
      styleReference: false,
      localUpdatedAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(caseRef.delete());
});

test("Cross-user access is strictly denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("cases")
      .doc("bob-case-1")
      .set(validCasePayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("cases").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("cases")
      .doc("bob-case-1")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("cases")
      .doc("bob-case-1")
      .update({ draftText: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("cases")
      .doc("bob-case-2")
      .set(validCasePayload(ALICE_UID))
  );
});

test("Red team rejects shadow keys, @DocumentId 'id' leakage, invalid enums, future timestamps, and immutable field mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const casesCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("cases");

  // Extra @DocumentId 'id' key must be rejected
  await assertFails(
    casesCol.doc("bad-id-key").set(validCasePayload(ALICE_UID, { id: "bad-id-key" }))
  );

  // Shadow/ghost field must be rejected
  await assertFails(
    casesCol.doc("shadow-key").set(validCasePayload(ALICE_UID, { isAdmin: true }))
  );

  // Invalid enum casing
  await assertFails(
    casesCol.doc("bad-type").set(validCasePayload(ALICE_UID, { caseType: "appeal" }))
  );

  // Future timestamp rejected
  await assertFails(
    casesCol
      .doc("future-ts")
      .set(validCasePayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Valid create, then immutable createdAt / userId update must fail
  const goodRef = casesCol.doc("immutable-check");
  await assertSucceeds(goodRef.set(validCasePayload(ALICE_UID)));
  await assertFails(
    goodRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    goodRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});
