const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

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

function pastDate(msOffset = 1000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated users cannot read or write any Zoya collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      category: "FACT",
      content: "User prefers Urdu",
      pinned: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Zohaib",
      preferredLanguage: "URDU",
      voiceName: "ur-PK-language",
      voiceSpeed: 1.0,
      voicePitch: 1.05,
      memoryConsentEnabled: true,
      biometricLockEnabled: false,
      offlineFallbackEnabled: true,
      darkThemeEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceSpeed: 1.15,
      updatedAt: pastDate(500),
    })
  );

  // Reject ghost field & future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      voiceSpeed: 1.2,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read/write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastDate(100) }));
});

test("Conversations and messages enforce parent existence, schema, and owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(3000);

  // Message without parent conversation must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1").set({
        userId: ALICE_UID,
        role: "user",
        content: "Zoya, kya haal hai?",
        language: "ROMAN_URDU",
        mode: "VOICE",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "Morning Greeting",
      summary: "Urdu voice check-in",
      language: "ROMAN_URDU",
      messageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").doc("msg_1").set({
        userId: ALICE_UID,
        role: "zoya",
        content: "Main bilkul theek hoon! Aaj aapki kya madad kar sakti hoon?",
        language: "ROMAN_URDU",
        mode: "VOICE",
        createdAt: now,
        updatedAt: now,
      })
  );

  // List queries scoped to user subcollection succeed for owner, fail for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
});

test("Memories, notes, reminders, automations, and gesture_mappings validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = pastDate(2000);

  // Reject extra `id` field (@DocumentId guard)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      id: "note_1",
      userId: ALICE_UID,
      title: "Bad Note",
      content: "Has id field",
      category: "NOTE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "Project Brief",
      content: "Zoya AI specs",
      category: "DOCUMENT",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set({
      userId: ALICE_UID,
      title: "Evening Call",
      details: "Call family",
      dueAtMillis: Date.now() + 3600000,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("automations").doc("auto_1").set({
      userId: ALICE_UID,
      title: "Open Spotify",
      actionType: "OPEN_APP",
      commandTrigger: "Zoya Spotify kholo",
      targetPayload: "com.spotify.music",
      status: "SUCCESS",
      requiresConfirmation: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("gesture_mappings").doc("gest_1").set({
      userId: ALICE_UID,
      gestureKey: "OPEN_PALM",
      actionKey: "ACTIVATE_GESTURE_MODE",
      enabled: true,
      calibrated: true,
      sensitivity: 0.75,
      createdAt: now,
      updatedAt: now,
    })
  );
});
