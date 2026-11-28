const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const COMMANDER_UID = "commander_uid";
const COMMANDER_EMAIL = "shonwilliam82@gmail.com";
const GUARD_UID = "guard_bob_uid";
const INTRUDER_UID = "intruder_eve_uid";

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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("operators").doc(GUARD_UID).get());
  await assertFails(unauthDb.collection("incidents").get());
  await assertFails(unauthDb.collection("alerts").get());
  await assertFails(
    unauthDb.collection("operators").doc(GUARD_UID).set({
      userId: GUARD_UID,
      name: "Bob Guard",
      phone: "0759000001",
      nin: "CM123456",
      zone: "Bamunanika",
      requestedRole: "Guard",
      role: "Guard",
      status: "PENDING",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Operator registration prevents self-approval, role escalation, and cross-user PII access", async () => {
  const guardDb = testEnv.authenticatedContext(GUARD_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID, { email: "eve@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  // Reject self-approved or Commander role on create
  await assertFails(
    guardDb.collection("operators").doc(GUARD_UID).set({
      userId: GUARD_UID,
      name: "Bob Guard",
      phone: "0759000001",
      nin: "CM123456",
      zone: "Bamunanika",
      requestedRole: "Guard",
      role: "Commander",
      status: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid PENDING registration succeeds (without @DocumentId 'id')
  await assertSucceeds(
    guardDb.collection("operators").doc(GUARD_UID).set({
      userId: GUARD_UID,
      name: "Bob Guard",
      phone: "0759000001",
      nin: "CM123456",
      zone: "Bamunanika",
      requestedRole: "Guard",
      role: "Guard",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Guard cannot self-approve via update
  await assertFails(
    guardDb.collection("operators").doc(GUARD_UID).update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Intruder cannot read Guard PII
  await assertFails(intruderDb.collection("operators").doc(GUARD_UID).get());
  await assertFails(intruderDb.collection("operators").get());
});

test("Email spoofing with unverified email cannot gain Commander access", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: COMMANDER_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofDb.collection("operators").get());
});

test("Commander approves operator and shared Command Center queries enforce viewerUids parity", async () => {
  const commanderDb = testEnv.authenticatedContext(COMMANDER_UID, {
    email: COMMANDER_EMAIL,
    email_verified: true,
  }).firestore();
  const guardDb = testEnv.authenticatedContext(GUARD_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID, {
    email: "eve@example.com",
    email_verified: true,
  }).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    guardDb.collection("operators").doc(GUARD_UID).set({
      userId: GUARD_UID,
      name: "Bob Guard",
      phone: "0759000001",
      nin: "CM123456",
      zone: "Bamunanika",
      requestedRole: "Guard",
      role: "Guard",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Commander approves Guard
  await assertSucceeds(
    commanderDb.collection("operators").doc(GUARD_UID).update({
      status: "APPROVED",
      activationCode: "BAMA-0001-8492",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Approved Guard creates an incident
  await assertSucceeds(
    guardDb.collection("incidents").doc("inc_1").set({
      userId: GUARD_UID,
      type: "Intruder",
      severity: "HIGH - URGENT",
      description: "Perimeter motion near Gate 1",
      reportedBy: "Bob Guard",
      zone: "Bamunanika",
      timestampLabel: "28 Nov 08:15",
      viewerUids: [GUARD_UID, COMMANDER_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Filtered query aligned with rules succeeds for Guard and Commander
  await assertSucceeds(
    commanderDb.collection("incidents").where("viewerUids", "array-contains", COMMANDER_UID).get()
  );
  await assertSucceeds(
    guardDb.collection("incidents").where("viewerUids", "array-contains", GUARD_UID).get()
  );

  // Unfiltered query or intruder query fails
  await assertFails(guardDb.collection("incidents").get());
  await assertFails(
    intruderDb.collection("incidents").where("viewerUids", "array-contains", GUARD_UID).get()
  );
});

test("IP cameras reject RTSP URLs and restrict creation to Commander", async () => {
  const commanderDb = testEnv.authenticatedContext(COMMANDER_UID, {
    email: COMMANDER_EMAIL,
    email_verified: true,
  }).firestore();
  const guardDb = testEnv.authenticatedContext(GUARD_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 1000);

  // Reject RTSP URL
  await assertFails(
    commanderDb.collection("ip_cameras").doc("ip_1").set({
      userId: COMMANDER_UID,
      name: "Gate 1 Cam",
      ipAddress: "192.168.1.64",
      zone: "Bamunanika",
      streamUrl: "rtsp://192.168.1.64:554/stream1",
      streamType: "mjpeg",
      subnet: "192.168.1.",
      addedBy: "Commander",
      viewerUids: [COMMANDER_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Guard cannot add IP camera
  await assertFails(
    guardDb.collection("ip_cameras").doc("ip_1").set({
      userId: GUARD_UID,
      name: "Gate 1 Cam",
      ipAddress: "192.168.1.64",
      zone: "Bamunanika",
      streamUrl: "http://192.168.1.64/mjpeg",
      streamType: "mjpeg",
      subnet: "192.168.1.",
      addedBy: "Bob Guard",
      viewerUids: [GUARD_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Commander valid MJPEG camera succeeds
  await assertSucceeds(
    commanderDb.collection("ip_cameras").doc("ip_1").set({
      userId: COMMANDER_UID,
      name: "Gate 1 Cam",
      ipAddress: "192.168.1.64",
      zone: "Bamunanika",
      streamUrl: "http://192.168.1.64/mjpeg",
      streamType: "mjpeg",
      subnet: "192.168.1.",
      addedBy: "Commander",
      viewerUids: [COMMANDER_UID],
      createdAt: now,
      updatedAt: now,
    })
  );
});
