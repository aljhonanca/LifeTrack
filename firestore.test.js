const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const CHARLIE_UID = "charlie_uid_3";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("circles").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauth.collection("circleInvites").doc("LIFE1234").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice",
      username: "alice",
      email: "alice@example.com",
      accountStatus: "ACTIVE",
      shareBattery: true,
      shareHistory: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile, device, location, activityLog, and savedPlace enforce strict owner isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Reyes",
      username: "alicereyes",
      email: "alice@example.com",
      accountStatus: "ACTIVE",
      shareBattery: true,
      shareHistory: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost field & cross-user access
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ fullName: "Hacked" }));

  // Device record
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").set({
      userId: ALICE_UID,
      deviceName: "Pixel 8",
      platform: "ANDROID",
      batteryLevel: 85,
      charging: false,
      connectionStatus: "ONLINE",
      trackingStatus: "ACTIVE",
      lastSeenMs: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("devices").get());

  // Location record
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("locations").doc("loc_1").set({
      userId: ALICE_UID,
      deviceId: "dev_1",
      latitude: 13.9214,
      longitude: 122.1004,
      address: "Gumaca, Quezon",
      accuracy: 8.5,
      speed: 1.2,
      recordedAtMs: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("locations").get());

  // Activity log record
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("activityLogs").doc("act_1").set({
      userId: ALICE_UID,
      deviceId: "dev_1",
      category: "LOCATION",
      title: "GPS Location Recorded",
      description: "Gumaca, Quezon",
      timestampMs: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("activityLogs").get());

  // Saved place
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("savedPlaces").doc("place_1").set({
      userId: ALICE_UID,
      placeName: "Home",
      latitude: 13.9214,
      longitude: 122.1004,
      radiusMeters: 150.0,
      alertOnArrive: true,
      alertOnLeave: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("savedPlaces").get());
});

test("LifeTrack Circle creation, invite preview, join, live sharing, alerts, and isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice creates circle + invite + own member doc atomically in batch
  const batch = alice.batch();
  batch.set(alice.collection("circles").doc("circle_1"), {
    circleName: "Family Circle",
    ownerId: ALICE_UID,
    ownerName: "Alice Reyes",
    invitationCode: "FAM889",
    memberUids: [ALICE_UID],
    createdAt: now,
    updatedAt: now,
  });
  batch.set(alice.collection("circleInvites").doc("FAM889"), {
    circleId: "circle_1",
    circleName: "Family Circle",
    ownerId: ALICE_UID,
    ownerName: "Alice Reyes",
    memberCount: 1,
    memberUids: [ALICE_UID],
    memberPreviewNames: ["Alice Reyes"],
    active: true,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(alice.collection("circles").doc("circle_1").collection("members").doc(ALICE_UID), {
    circleId: "circle_1",
    userId: ALICE_UID,
    displayName: "Alice Reyes",
    role: "OWNER",
    memberUids: [ALICE_UID],
    locationSharingEnabled: true,
    historySharingEnabled: true,
    batterySharingEnabled: true,
    batteryLevel: 90,
    charging: false,
    online: true,
    latitude: 13.9214,
    longitude: 122.1004,
    address: "Gumaca, Quezon",
    accuracy: 10.0,
    speed: 0.0,
    lastLocationAtMs: Date.now() - 2000,
    joinedAtMs: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Invite list query must fail (no scraping), single doc get succeeds
  await assertFails(bob.collection("circleInvites").get());
  await assertSucceeds(bob.collection("circleInvites").doc("FAM889").get());

  // Unfiltered circles list fails; filtered list for non-member returns empty / non-member get fails
  await assertFails(bob.collection("circles").get());
  await assertFails(bob.collection("circles").doc("circle_1").get());

  // Bob joins circle_1 atomically
  const bobBatch = bob.batch();
  bobBatch.update(bob.collection("circles").doc("circle_1"), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: new Date(Date.now() - 1000),
  });
  bobBatch.update(bob.collection("circleInvites").doc("FAM889"), {
    memberCount: 2,
    memberUids: [ALICE_UID, BOB_UID],
    memberPreviewNames: ["Alice Reyes", "Bob Santos"],
    updatedAt: new Date(Date.now() - 1000),
  });
  bobBatch.set(bob.collection("circles").doc("circle_1").collection("members").doc(BOB_UID), {
    circleId: "circle_1",
    userId: BOB_UID,
    displayName: "Bob Santos",
    role: "MEMBER",
    memberUids: [ALICE_UID, BOB_UID],
    locationSharingEnabled: true,
    historySharingEnabled: false,
    batterySharingEnabled: true,
    batteryLevel: 76,
    charging: true,
    online: true,
    latitude: 13.9300,
    longitude: 122.1100,
    address: "School Campus",
    accuracy: 12.0,
    speed: 0.0,
    lastLocationAtMs: Date.now() - 1000,
    joinedAtMs: Date.now() - 1000,
    createdAt: now,
    updatedAt: new Date(Date.now() - 1000),
  });
  bobBatch.update(bob.collection("circles").doc("circle_1").collection("members").doc(ALICE_UID), {
    memberUids: [ALICE_UID, BOB_UID],
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(bobBatch.commit());

  // Alice and Bob can query circles and members
  await assertSucceeds(
    alice.collection("circles").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bob.collection("circles").doc("circle_1").collection("members").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Charlie (non-member) cannot read circle, members, alerts, or sharedLocations
  await assertFails(charlie.collection("circles").doc("circle_1").get());
  await assertFails(
    charlie.collection("circles").doc("circle_1").collection("members").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Bob updates his live location
  await assertSucceeds(
    bob.collection("circles").doc("circle_1").collection("members").doc(BOB_UID).update({
      latitude: 13.935,
      longitude: 122.115,
      address: "Main Library",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot spoof Alice's location
  await assertFails(
    bob.collection("circles").doc("circle_1").collection("members").doc(ALICE_UID).update({
      latitude: 0.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice publishes an arrival alert and shared location
  await assertSucceeds(
    alice.collection("circles").doc("circle_1").collection("alerts").doc("alert_1").set({
      circleId: "circle_1",
      memberUid: ALICE_UID,
      memberName: "Alice Reyes",
      placeName: "Home",
      alertType: "ARRIVED",
      memberUids: [ALICE_UID, BOB_UID],
      timestampMs: Date.now() - 500,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("circles").doc("circle_1").collection("sharedLocations").doc("sloc_1").set({
      circleId: "circle_1",
      userId: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      latitude: 13.9214,
      longitude: 122.1004,
      address: "Home",
      accuracy: 8.0,
      speed: 0.0,
      recordedAtMs: Date.now() - 500,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    charlie.collection("circles").doc("circle_1").collection("alerts").get()
  );
  await assertFails(
    charlie.collection("circles").doc("circle_1").collection("alerts").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlie.collection("circles").doc("circle_1").collection("alerts").doc("alert_1").get()
  );
});
