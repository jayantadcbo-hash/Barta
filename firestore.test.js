const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_1";
const BOB = "bob_uid_2";
const EVE = "eve_uid_3";
const PHONE_HASH = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90";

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

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

test("Unauthenticated users are denied everywhere", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE).get());
  await assertFails(unauth.collection("directory").doc(ALICE).get());
  await assertFails(unauth.collection("phone_index").doc(PHONE_HASH).get());
  await assertFails(unauth.collection("chats").where("participantUids", "array-contains", ALICE).get());
  await assertFails(unauth.collection("statuses").where("viewerUids", "array-contains", ALICE).get());
  await assertFails(unauth.collection("calls").where("participantUids", "array-contains", ALICE).get());
});

test("Private user profile enforces owner-only access and rejects ghost/ID fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      displayName: "Alice",
      phoneNumber: "+8801712345678",
      email: "alice@example.com",
      about: "Using Barta",
      avatarColorHex: "#0B6E4F",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEtest",
      safetyFingerprint: "12345-67890",
      onlineStatus: "ONLINE",
      notificationsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      about: "Encrypted chats only",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read & write denied (PII isolation)
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  await assertFails(bobDb.collection("users").doc(ALICE).update({ about: "Hacked", updatedAt: pastDate(500) }));

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      about: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Phone index supports exact get without list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("phone_index").doc(PHONE_HASH).set({
      userId: ALICE,
      displayName: "Alice",
      maskedPhone: "•••• 5678",
      about: "Hello",
      avatarColorHex: "#0B6E4F",
      publicKeyBase64: "key_base64",
      safetyFingerprint: "ABCD-EFGH",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("phone_index").doc(PHONE_HASH).get());
  await assertFails(bobDb.collection("phone_index").get());
  await assertFails(bobDb.collection("phone_index").doc(PHONE_HASH).update({ displayName: "Spoof", updatedAt: pastDate(500) }));
});

test("Chats and E2EE messages enforce participant isolation and denormalized queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const eveDb = testEnv.authenticatedContext(EVE).firestore();
  const chatId = `${ALICE}_${BOB}`;
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantUids: [ALICE, BOB],
      groupChat: false,
      selfChat: false,
      title: "Bob",
      peerUid: BOB,
      peerName: "Bob",
      avatarColorHex: "#0B6E4F",
      lastSenderId: ALICE,
      lastSenderName: "Alice",
      lastMessagePreview: "Encrypted message",
      lastMessageType: "TEXT",
      unreadCount: 1,
      mutedByUids: [],
      pinnedByUids: [],
      encryptionEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      participantUids: [ALICE, BOB],
      senderId: ALICE,
      senderName: "Alice",
      ciphertext: "dGVzdF9jaXBoZXJ0ZXh0",
      iv: "dGVzdF9pdg==",
      messageType: "TEXT",
      durationSec: 0,
      readByUids: [ALICE],
      encrypted: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered participant queries succeed for Alice & Bob
  await assertSucceeds(aliceDb.collection("chats").where("participantUids", "array-contains", ALICE).get());
  await assertSucceeds(bobDb.collection("chats").doc(chatId).collection("messages").where("participantUids", "array-contains", BOB).get());

  // Unfiltered query & outsider Eve direct read denied; Eve's filtered query returns empty (zero leak)
  await assertFails(aliceDb.collection("chats").get());
  await assertFails(eveDb.collection("chats").doc(chatId).get());
  await assertFails(eveDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").get());
  await assertFails(eveDb.collection("chats").doc(chatId).collection("messages").get());
  const eveFiltered = await assertSucceeds(
    eveDb.collection("chats").doc(chatId).collection("messages").where("participantUids", "array-contains", EVE).get()
  );
  if (eveFiltered.size !== 0) {
    throw new Error(`Expected 0 leaked messages for Eve, got ${eveFiltered.size}`);
  }

  // Bob can mark read, cannot alter senderId or ciphertext
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      readByUids: [ALICE, BOB],
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      ciphertext: "tampered",
      updatedAt: pastDate(500),
    })
  );
});

test("Statuses enforce viewerUids scoping and allow viewers to mark seen only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const eveDb = testEnv.authenticatedContext(EVE).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_1").set({
      userId: ALICE,
      authorName: "Alice",
      avatarColorHex: "#0B6E4F",
      caption: "Good morning from Dhaka!",
      bgColorHex: "#0B6E4F",
      viewerUids: [ALICE, BOB],
      seenByUids: [ALICE],
      expiresAtEpochMs: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("statuses").where("viewerUids", "array-contains", BOB).get());
  await assertFails(eveDb.collection("statuses").doc("st_1").get());
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_1").update({
      seenByUids: [ALICE, BOB],
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("statuses").doc("st_1").update({
      caption: "Hijacked",
      updatedAt: pastDate(500),
    })
  );
});

test("Voice calls enforce terminal state locking once ended", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE,
      callerName: "Alice",
      calleeId: BOB,
      calleeName: "Bob",
      participantUids: [ALICE, BOB],
      callState: "RINGING",
      mutedByCaller: false,
      mutedByCallee: false,
      speakerEnabled: false,
      durationSec: 0,
      encryptedCallCode: "4F9A-22C1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      callState: "CONNECTED",
      updatedAt: pastDate(1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").update({
      callState: "ENDED",
      durationSec: 42,
      updatedAt: pastDate(500),
    })
  );

  // Terminal state lock prevents reviving an ended call
  await assertFails(
    bobDb.collection("calls").doc("call_1").update({
      callState: "CONNECTED",
      updatedAt: pastDate(200),
    })
  );
});

test("Linked devices are strictly owner-scoped", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("linked_devices").doc("dev_1").set({
      userId: ALICE,
      deviceName: "Barta Web — Chrome",
      platform: "WEB",
      pairingCode: "8492-1043",
      deviceStatus: "ACTIVE",
      primaryDevice: false,
      lastActiveLabel: "Active now",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("linked_devices").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("linked_devices").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("linked_devices").doc("dev_1").update({
      deviceStatus: "REVOKED",
      lastActiveLabel: "Logged out",
      updatedAt: pastDate(500),
    })
  );
});

test("Encrypted photo messages and status images allow <=200KB and reject oversized payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const chatId = `${ALICE}_${BOB}`;
  const ts = pastDate();
  const validPhotoB64 = "A".repeat(45000);
  const oversizedPhotoB64 = "A".repeat(210000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("img_ok").set({
      participantUids: [ALICE, BOB],
      senderId: ALICE,
      senderName: "Alice",
      ciphertext: validPhotoB64,
      iv: "dGVzdF9pdg==",
      messageType: "IMAGE_REF",
      durationSec: 0,
      readByUids: [ALICE],
      encrypted: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("img_too_big").set({
      participantUids: [ALICE, BOB],
      senderId: ALICE,
      senderName: "Alice",
      ciphertext: oversizedPhotoB64,
      iv: "dGVzdF9pdg==",
      messageType: "IMAGE_REF",
      durationSec: 0,
      readByUids: [ALICE],
      encrypted: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_photo").set({
      userId: ALICE,
      authorName: "Alice",
      avatarColorHex: "#0B6E4F",
      caption: "Sunset",
      bgColorHex: "#0B6E4F",
      imageDataBase64: validPhotoB64,
      viewerUids: [ALICE, BOB],
      seenByUids: [ALICE],
      expiresAtEpochMs: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("statuses").doc("st_photo_big").set({
      userId: ALICE,
      authorName: "Alice",
      avatarColorHex: "#0B6E4F",
      caption: "Huge",
      bgColorHex: "#0B6E4F",
      imageDataBase64: oversizedPhotoB64,
      viewerUids: [ALICE, BOB],
      seenByUids: [ALICE],
      expiresAtEpochMs: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
