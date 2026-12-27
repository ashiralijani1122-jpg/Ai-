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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user denied on all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("messages").get());
  await assertFails(db.collection("workspaces").doc("CREW-1234").get());
});

test("User profile owner create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ali",
      preferredLanguage: "AUTO",
      ttsRate: 1.0,
      voiceEnabled: true,
      rememberHistory: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial settings update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "ROMAN_URDU",
      youtubeHandle: "@alicreates",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hack", updatedAt: now }));

  // Unexpected field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: now,
    })
  );
});

test("Independent agent messages and task terminal locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      agentId: "RESEARCH",
      role: "AGENT",
      text: "Found 3 live sources",
      sources: ["Wikipedia|https://en.wikipedia.org/wiki/AI"],
      actionTag: "WEB_CITED_1",
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("messages").get());

  // Task lifecycle & terminal lock
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      agentId: "CREATOR",
      title: "Draft YouTube hook",
      summary: "Working",
      status: "RUNNING",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      status: "COMPLETED",
      summary: "Done",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Completed task cannot be mutated again
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      status: "RUNNING",
      summary: "Reopened",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("YouTube audits owner isolation and immutable updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtube_audits").doc("aud_1").set({
      userId: ALICE_UID,
      videoTitle: "How AI Works in 2026",
      seoScore: 82,
      ctrScore: 76,
      verdict: "Strong potential",
      whatsRight: ["Clear number"],
      suggestedTags: ["ai", "tutorial"],
      createdAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("youtube_audits").doc("aud_1").update({
      seoScore: 99,
    })
  );
});

test("Collaborative workspace room create, self-join, live edit, and unfiltered list denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("workspaces").doc("CREW-4821").set({
      ownerId: ALICE_UID,
      name: "Viral AI Video",
      joinCode: "CREW-4821",
      memberUids: [ALICE_UID],
      activeScript: "Hook line",
      videoTitle: "Draft Title",
      editPlan: "",
      researchNotes: "",
      lastEditedBy: "Ali",
      lastEditedAgent: "Nova",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered list denied
  await assertFails(bobDb.collection("workspaces").get());

  // Non-member cannot overwrite script before joining
  await assertFails(
    bobDb.collection("workspaces").doc("CREW-4821").update({
      activeScript: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-member can self-join with exact room code (append self only)
  await assertSucceeds(
    bobDb.collection("workspaces").doc("CREW-4821").update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Now Bob can see room in filtered list query and make live edits
  await assertSucceeds(
    bobDb.collection("workspaces").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("workspaces").doc("CREW-4821").update({
      activeScript: "Hook + Story edit by Bob",
      lastEditedBy: "Bob",
      lastEditedAgent: "Live Edit",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Non-owner cannot delete room
  await assertFails(bobDb.collection("workspaces").doc("CREW-4821").delete());
  await assertSucceeds(aliceDb.collection("workspaces").doc("CREW-4821").delete());
});
