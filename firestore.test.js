const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write any user data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Anon",
      email: "a@example.com",
      preferredLanguage: "UZ",
      agentToolsEnabled: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
});

test("Owner can create, update, and list profile, memories, spaces, and conversations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  // User Profile create & partial update (photoUrl omitted when null)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Temurbek",
      email: "temurbek@example.com",
      preferredLanguage: "UZ",
      agentToolsEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Temurbek K.",
      updatedAt: updated,
    })
  );

  // Memory create, update, list
  const memRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memories")
    .doc("mem_1");
  await assertSucceeds(
    memRef.set({
      userId: ALICE_UID,
      fact: "Kotlin va Jetpack Compose dasturchisi",
      localId: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    memRef.update({
      fact: "Android Senior Engineer",
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );

  // Space create & update
  const spaceRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("spaces")
    .doc("space_10");
  await assertSucceeds(
    spaceRef.set({
      userId: ALICE_UID,
      name: "Dasturchi",
      description: "Toza Kotlin arxitekturasi",
      instructions: "Har doim aniq va ishlaydigan kod yoz.",
      defaultFocus: "ALL",
      iconKey: "code",
      builtinFlag: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    spaceRef.update({
      name: "Android Architect",
      updatedAt: updated,
    })
  );

  // Conversation summary create & update
  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_5");
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "YouTube va Ekran Agent",
      pinned: true,
      lastPreview: "YouTube ochildi",
      messageCount: 4,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    convRef.update({
      messageCount: 6,
      updatedAt: updated,
    })
  );
});

test("Cross-user access, shadow fields, future timestamps, and immutable field edits are rejected", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const past = new Date(Date.now() - 10000);
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      preferredLanguage: "EN",
      agentToolsEnabled: true,
      createdAt: past,
      updatedAt: past,
    });
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("memories")
      .doc("mem_9")
      .set({
        userId: BOB_UID,
        fact: "Bob private memory",
        localId: 9,
        createdAt: past,
        updatedAt: past,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 2000);

  // Cross-user read & write denied
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("memories").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("memories")
      .doc("mem_9")
      .update({ fact: "Hacked", updatedAt: past })
  );

  // Shadow / unexpected field rejected (including 'id')
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_bad")
      .set({
        id: "mem_bad",
        userId: ALICE_UID,
        fact: "With extra id field",
        localId: 2,
        createdAt: past,
        updatedAt: past,
      })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_future")
      .set({
        userId: ALICE_UID,
        fact: "Tampered future timestamp",
        localId: 3,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: past,
      })
  );

  // Immutable createdAt mutation rejected
  await aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("memories")
    .doc("mem_imm")
    .set({
      userId: ALICE_UID,
      fact: "Original",
      localId: 4,
      createdAt: past,
      updatedAt: past,
    });
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("memories")
      .doc("mem_imm")
      .update({
        createdAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );
});
