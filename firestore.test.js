const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const firebase = require("firebase/compat/app");
require("firebase/compat/firestore");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowTs() {
  return firebase.firestore.FieldValue.serverTimestamp();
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

test("Unauthenticated users cannot read or write any continuity collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection(`users/${ALICE_UID}/devices`).get());
  await assertFails(unauth.collection(`users/${ALICE_UID}/playbackSync`).get());
  await assertFails(
    unauth.doc(`users/${ALICE_UID}/devices/dev_1`).set({
      userId: ALICE_UID,
      deviceName: "Pixel",
      platform: "ANDROID",
      appVersion: "1.0",
      capabilities: ["CAST"],
      status: "ACTIVE",
      lastSeenAt: nowTs(),
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

test("Cross-user isolation: Bob cannot read, create, update, or delete Alice's continuity records", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_alice`).set({
      userId: ALICE_UID,
      deviceName: "Alice Phone",
      platform: "ANDROID",
      appVersion: "1.0",
      capabilities: ["CAST", "DLNA"],
      status: "ACTIVE",
      lastSeenAt: nowTs(),
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertFails(bobDb.collection(`users/${ALICE_UID}/devices`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/devices/dev_alice`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/devices/dev_alice`).update({ deviceName: "Hijacked", updatedAt: nowTs() }));
  await assertFails(bobDb.doc(`users/${ALICE_UID}/devices/dev_alice`).delete());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/devices/dev_bob`).set({
      userId: BOB_UID,
      deviceName: "Spoof",
      platform: "ANDROID",
      appVersion: "1.0",
      capabilities: [],
      status: "ACTIVE",
      lastSeenAt: nowTs(),
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});

test("Devices collection: create, rename, terminal REVOKED lock, shadow field rejection, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject ghost field (@DocumentId `id`)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_bad`).set({
      id: "dev_bad",
      userId: ALICE_UID,
      deviceName: "Phone",
      platform: "ANDROID",
      appVersion: "1.0",
      capabilities: ["CAST"],
      status: "ACTIVE",
      lastSeenAt: nowTs(),
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).set({
      userId: ALICE_UID,
      deviceName: "Pixel 9 Pro",
      platform: "ANDROID",
      appVersion: "1.0",
      capabilities: ["CAST", "DLNA", "SMB", "ANDROID_AUTO"],
      status: "ACTIVE",
      lastSeenAt: nowTs(),
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Rename succeeds while ACTIVE
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).update({
      deviceName: "Pixel Living Room",
      lastSeenAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).update({
      deviceName: "Future Device",
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Forged past client timestamp rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).update({
      deviceName: "Backdated Device",
      updatedAt: new Date(Date.now() - 60000),
    })
  );

  // Revoke succeeds
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).update({
      status: "REVOKED",
      updatedAt: nowTs(),
    })
  );

  // Terminal state lock: REVOKED device cannot be reactivated
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).update({
      status: "ACTIVE",
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/devices/dev_1`).delete());
});

test("PlaybackSync collection: valid create, strictly increasing version update, and replay/regression rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const fp = "fp_track_9f8a7b6c5d4e";

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/playbackSync/${fp}`).set({
      userId: ALICE_UID,
      mediaFingerprint: fp,
      title: "Midnight Synth",
      artist: "Nova",
      album: "Neon Nights",
      mediaType: "AUDIO",
      durationMs: 245000,
      positionMs: 42000,
      completed: false,
      sourceDeviceId: "dev_1",
      sourceDeviceName: "Pixel",
      syncVersion: 2,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/playbackSync/${fp}`).update({
      positionMs: 120000,
      syncVersion: 3,
      updatedAt: nowTs(),
    })
  );

  // Equal version replay blocked
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/playbackSync/${fp}`).update({
      positionMs: 125000,
      syncVersion: 3,
      updatedAt: nowTs(),
    })
  );

  // Regression blocked
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/playbackSync/${fp}`).update({
      positionMs: 10000,
      syncVersion: 1,
      updatedAt: nowTs(),
    })
  );

  // Empty collection list query succeeds on user-scoped subcollection
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/playbackSync`).orderBy("updatedAt", "desc").get());
});

test("SharedPlaylists, SharedBookmarks, SharedNotes, SyncConflicts, and ContinuityPrefs parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sharedPlaylists/pl_1`).set({
      userId: ALICE_UID,
      name: "Road Trip",
      description: "Night drive",
      itemFingerprints: ["fp_12345678", "fp_87654321"],
      sourceDeviceId: "dev_1",
      syncVersion: 1,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sharedBookmarks/bm_1`).set({
      userId: ALICE_UID,
      mediaFingerprint: "fp_12345678",
      mediaTitle: "Kotlin Talk",
      timestampMs: 90000,
      title: "Key Slide",
      notes: "Remember coroutine scope",
      sourceDeviceId: "dev_1",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/sharedNotes/note_1`).set({
      userId: ALICE_UID,
      mediaFingerprint: "fp_12345678",
      mediaTitle: "Kotlin Talk",
      timestampMs: 90000,
      title: "Structured Concurrency",
      content: "Parent scope awaits child coroutines.",
      tags: ["kotlin", "coroutines"],
      sourceDeviceId: "dev_1",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/syncConflicts/conf_1`).set({
      userId: ALICE_UID,
      entityType: "PLAYBACK",
      entityKey: "fp_12345678",
      mediaTitle: "Kotlin Talk",
      localSummary: "Local 02:10 on Pixel",
      remoteSummary: "Cloud 05:40 on Tablet",
      localPositionMs: 130000,
      remotePositionMs: 340000,
      status: "OPEN",
      sourceDeviceId: "dev_1",
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/syncConflicts/conf_1`).update({
      status: "RESOLVED_REMOTE",
      updatedAt: nowTs(),
    })
  );

  // Terminal state lock on resolved conflict
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/syncConflicts/conf_1`).update({
      status: "OPEN",
      updatedAt: nowTs(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/continuityPrefs/config`).set({
      userId: ALICE_UID,
      syncPositions: true,
      syncPlaylists: true,
      syncBookmarks: true,
      syncNotes: false,
      syncPreferences: true,
      conflictPolicy: "ASK_USER",
      wifiOnly: true,
      preferredAudioLang: "en",
      preferredSubtitleLang: "en",
      defaultPlaybackSpeed: 1.25,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );

  // Invalid doc ID for continuityPrefs rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/continuityPrefs/other`).set({
      userId: ALICE_UID,
      syncPositions: true,
      syncPlaylists: true,
      syncBookmarks: true,
      syncNotes: false,
      syncPreferences: true,
      conflictPolicy: "ASK_USER",
      wifiOnly: true,
      preferredAudioLang: "en",
      preferredSubtitleLang: "en",
      defaultPlaybackSpeed: 1.0,
      createdAt: nowTs(),
      updatedAt: nowTs(),
    })
  );
});
