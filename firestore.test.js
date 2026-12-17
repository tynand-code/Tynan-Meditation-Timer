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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "Alice",
    preferredDurationMinutes: 20,
    themeMode: "DARK",
    keepScreenOn: true,
    autoDoNotDisturb: true,
    autoPauseExternalAudio: true,
    ytMusicLinks: [
      {
        label: "30 Min Ambient Piano",
        url: "https://music.youtube.com/playlist?list=PL12345",
      },
    ],
    chimeEnabled: true,
    chimeMinIntervalMinutes: 20,
    chimeMaxIntervalMinutes: 60,
    chimeStartHour: 8,
    chimeEndHour: 20,
    chimeSilentVibration: false,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSession(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    durationMinutes: 20,
    targetMinutes: 20,
    dateKey: "2026-12-17",
    usedYouTubeMusic: true,
    usedDoNotDisturb: true,
    completedAt: ts,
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

test("Unauthenticated user: denied all reads and writes on users and sessions", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .set(validSession(ALICE_UID))
  );
});

test("Authenticated owner: can create, read, and partially update own profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update mirroring Kotlin repository updatePreferences()
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredDurationMinutes: 30,
      autoDoNotDisturb: false,
      chimeMinIntervalMinutes: 60,
      chimeMaxIntervalMinutes: 120,
      chimeSilentVibration: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid interval bounds (max < min)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chimeMinIntervalMinutes: 90,
      chimeMaxIntervalMinutes: 30,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid daytime window (endHour <= startHour)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      chimeStartHour: 20,
      chimeEndHour: 8,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated user: cannot list users collection or access another user's profile", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(validProfile(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      preferredDurationMinutes: 60,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: can create, list, order, and delete own sessions; cannot update or inject id", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sessionsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sessions");

  // Empty subcollection list query must succeed (matches Kotlin observeSessions)
  await assertSucceeds(sessionsCol.orderBy("completedAt", "desc").get());

  // Valid Kotlin session create payload (no @DocumentId `id` field)
  await assertSucceeds(sessionsCol.doc("sess_1").set(validSession(ALICE_UID)));

  // List query after insert
  await assertSucceeds(sessionsCol.orderBy("completedAt", "desc").get());

  // Reject extra `id` field on create
  await assertFails(
    sessionsCol.doc("sess_2").set({
      id: "sess_2",
      ...validSession(ALICE_UID),
    })
  );

  // Reject future tampered timestamp
  await assertFails(
    sessionsCol
      .doc("sess_future")
      .set(validSession(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Reject invalid dateKey format
  await assertFails(
    sessionsCol.doc("sess_bad_date").set({
      ...validSession(ALICE_UID),
      dateKey: "12/17/2026",
    })
  );

  // Sessions are immutable (updates rejected)
  await assertFails(sessionsCol.doc("sess_1").update({ durationMinutes: 60 }));

  // Owner can delete accidental session
  await assertSucceeds(sessionsCol.doc("sess_1").delete());
});

test("Cross-user isolation: cannot read, list, create, or delete another user's sessions", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("sessions")
      .doc("bob_sess_1")
      .set(validSession(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobSessions = aliceDb
    .collection("users")
    .doc(BOB_UID)
    .collection("sessions");

  await assertFails(bobSessions.get());
  await assertFails(bobSessions.doc("bob_sess_1").get());
  await assertFails(bobSessions.doc("spoof_1").set(validSession(ALICE_UID)));
  await assertFails(bobSessions.doc("bob_sess_1").delete());
});
