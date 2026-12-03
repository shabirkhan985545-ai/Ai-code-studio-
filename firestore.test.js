const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dev_123";
const BOB_UID = "bob_dev_456";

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

function validProjectPayload(uid, now) {
  return {
    userId: uid,
    name: "ShopFlow",
    packageName: "com.studio.shopflow",
    description: "Modern shopping app",
    language: "KOTLIN",
    templateId: "shopping",
    minSdk: 24,
    targetSdk: 35,
    versionCode: 1,
    versionName: "1.0.0",
    primaryColorHex: "#8B5CF6",
    secondaryColorHex: "#3B82F6",
    splashEnabled: true,
    fileCount: 12,
    lastBuildStatus: "IDLE",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated user cannot read or write profiles or projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, now))
  );
});

test("Authenticated owner can create, list, and partially update projects", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      name: "ShopFlow Pro",
      fileCount: 15,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' leakage
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      ...validProjectPayload(ALICE_UID, created),
      id: "proj_2",
    })
  );
});

test("Subcollections require parent project existence and isolate across users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Orphaned file write without parent project must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("missing_proj").collection("files").doc("f1").set({
      userId: ALICE_UID,
      projectId: "missing_proj",
      relativePath: "app/build.gradle.kts",
      content: "plugins {}",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, now))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("files").doc("f1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      relativePath: "app/build.gradle.kts",
      content: "plugins {}",
      updatedAt: now,
    })
  );

  // Bob cannot read or write Alice's project or files
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("files").doc("f1").get()
  );
});

test("Build records enforce terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, now))
  );

  const buildRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("builds").doc("b1");
  await assertSucceeds(
    buildRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      targetType: "DEBUG_APK",
      status: "BUILDING",
      durationMs: 1200,
      summary: "Compiling...",
      createdAt: now,
    })
  );

  await assertSucceeds(
    buildRef.update({
      status: "SUCCESS",
      durationMs: 14500,
      summary: "APK built",
    })
  );

  // Terminal state lock: subsequent update after SUCCESS must fail
  await assertFails(
    buildRef.update({
      status: "FAILED",
      summary: "Tampered",
    })
  );
});

test("Project versions and AI memory enforce ownership, parent existence, and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set(validProjectPayload(ALICE_UID, now))
  );

  const verRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("versions").doc("v1");
  await assertSucceeds(
    verRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      versionNumber: 1,
      label: "Initial AI Generation",
      sourceKind: "AI_CREATE",
      fileCount: 12,
      sizeBytes: 18420,
      createdAt: now,
    })
  );

  // Versions are immutable snapshots
  await assertFails(verRef.update({ label: "Edited" }));

  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("memory").doc("context");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      architectureSummary: "Single-activity Compose MVVM",
      preservedFeatures: ["Bottom Navigation", "Cart Screen"],
      keyFileRoles: ["MainActivity.kt: Entry UI"],
      lastModifiedSummary: "Initial generation",
      updatedAt: now,
    })
  );

  await assertSucceeds(
    memRef.update({
      preservedFeatures: ["Bottom Navigation", "Cart Screen", "Checkout"],
      lastModifiedSummary: "Added checkout",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("memory").doc("context").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").collection("versions").get());
});

