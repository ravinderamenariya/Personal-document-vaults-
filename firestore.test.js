const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-careerva-d1c2876d-badd-4a26-8c4d-02ef1637d7e0";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function validDocPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Senior Android Engineer Resume",
    category: "RESUME",
    fileName: "resume_2026.pdf",
    mimeType: "application/pdf",
    fileSizeBytes: 245760,
    localFilePath: "/data/user/0/com.aistudio.careervault.kwrntq/files/vault_docs/doc1_resume_2026.pdf",
    sourceUri: "content://com.android.providers.downloads.documents/document/42",
    issuer: "Self",
    notes: "Primary tailored resume for mobile leadership roles.",
    tags: ["android", "kotlin"],
    pinned: true,
    credentialStatus: "ACTIVE",
    issuedDate: "2026-01-15",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validProfilePayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    displayName: "Alice Rivera",
    email: "alice@example.com",
    targetRole: "Staff Android Engineer",
    headline: "Building offline-first Kotlin & Compose apps",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated user cannot read or write profiles or documents", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("documents").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_1").set(validDocPayload(ALICE_UID))
  );
});

test("Owner can create, read, update, and delete their own UserProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validProfilePayload(ALICE_UID)));
  await assertSucceeds(profileRef.get());

  // Partial update keeping userId and createdAt immutable
  await assertSucceeds(
    profileRef.update({
      targetRole: "Principal Android Engineer",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing /users is denied (PII protection)
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read & write denied
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Spoofed" }));

  // Future timestamp rejected
  await assertFails(
    profileRef.update({
      targetRole: "Time Traveler",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(profileRef.delete());
});

test("Owner can create, list, update, pin, and delete VaultDocument (Kotlin-mirrored payload)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docsCol = aliceDb.collection("users").doc(ALICE_UID).collection("documents");

  // Empty subcollection list must succeed without reading existing()
  await assertSucceeds(docsCol.get());

  // Create without @DocumentId "id" key
  await assertSucceeds(docsCol.doc("doc_001").set(validDocPayload(ALICE_UID)));
  await assertSucceeds(docsCol.doc("doc_001").get());
  await assertSucceeds(docsCol.get());

  // Quick pin toggle action
  await assertSucceeds(
    docsCol.doc("doc_001").update({
      pinned: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Credential status action
  await assertSucceeds(
    docsCol.doc("doc_001").update({
      credentialStatus: "EXPIRING_SOON",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Full metadata edit preserving createdAt and userId
  await assertSucceeds(
    docsCol.doc("doc_001").update({
      title: "Updated Resume 2026",
      category: "PORTFOLIO",
      issuer: "Personal",
      notes: "Updated links",
      tags: ["kotlin", "compose", "firebase"],
      expiryDate: "2028-01-15",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  await assertSucceeds(docsCol.doc("doc_001").delete());
});

test("Security bounds reject ghost fields, @DocumentId id key, bad enums, wrong owner, and oversized values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docsCol = aliceDb.collection("users").doc(ALICE_UID).collection("documents");

  // Create valid baseline doc
  await assertSucceeds(docsCol.doc("doc_valid").set(validDocPayload(ALICE_UID)));

  // Reject ghost field on create
  await assertFails(docsCol.doc("doc_ghost").set(validDocPayload(ALICE_UID, { isVerified: true })));

  // Reject redundant @DocumentId "id" key in map
  await assertFails(docsCol.doc("doc_with_id").set(validDocPayload(ALICE_UID, { id: "doc_with_id" })));

  // Reject invalid category enum casing
  await assertFails(docsCol.doc("doc_bad_cat").set(validDocPayload(ALICE_UID, { category: "resume" })));

  // Reject invalid status enum
  await assertFails(docsCol.doc("doc_bad_status").set(validDocPayload(ALICE_UID, { credentialStatus: "UNKNOWN" })));

  // Reject spoofed userId
  await assertFails(docsCol.doc("doc_spoof").set(validDocPayload(BOB_UID)));

  // Reject immutable createdAt mutation on update
  await assertFails(
    docsCol.doc("doc_valid").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject oversized title (>120 chars)
  await assertFails(
    docsCol.doc("doc_valid").update({
      title: "A".repeat(121),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject >10 tags
  await assertFails(
    docsCol.doc("doc_tags").set(
      validDocPayload(ALICE_UID, {
        tags: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11"],
      })
    )
  );

  // Reject cross-user get, list, update, delete
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDocsAsBob = bobDb.collection("users").doc(ALICE_UID).collection("documents");
  await assertFails(aliceDocsAsBob.get());
  await assertFails(aliceDocsAsBob.doc("doc_valid").get());
  await assertFails(aliceDocsAsBob.doc("doc_valid").update({ pinned: false, updatedAt: new Date(Date.now() - 100) }));
  await assertFails(aliceDocsAsBob.doc("doc_valid").delete());
});

test("Optional fields may be omitted cleanly when null keys are stripped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc("doc_minimal").set({
      userId: ALICE_UID,
      title: "Minimal Certificate",
      category: "CERTIFICATE",
      fileName: "cert.pdf",
      mimeType: "application/pdf",
      fileSizeBytes: 1024,
      pinned: false,
      credentialStatus: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Verify Aadhaar, PAN Card, Marksheet, and Passport categories are accepted
  for (const cat of ["AADHAAR", "PAN_CARD", "MARKSHEET", "PASSPORT", "ID_PROOF"]) {
    await assertSucceeds(
      aliceDb.collection("users").doc(ALICE_UID).collection("documents").doc(`doc_${cat.toLowerCase()}`).set(
        validDocPayload(ALICE_UID, { category: cat, title: `${cat} Document` })
      )
    );
  }
});
