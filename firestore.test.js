const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_elder_01";
const BOB_UID = "bob_other_02";
const CAREGIVER_EMAIL = "daughter@example.com";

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

test("Unauthenticated user: cannot read or write vault or health_records", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("health_records").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("health_records").doc("rec_1").set({
      userId: ALICE_UID,
      recordType: "MEDICATION",
      dateKey: "2026-11-26",
      encryptedPayload: "dGVzdF9jaXBoZXI=",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: VaultConfig create (with 3-month trial) and action-based updates succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const trialStart = Date.now() - 5000;
  const trialEnd = trialStart + 90 * 24 * 60 * 60 * 1000;

  await assertSucceeds(
    aliceDb.runTransaction(async (tx) => {
      tx.set(aliceDb.collection("trial_program").doc("founders_10000"), {
        claimedCount: 1,
        maxUsers: 10000,
        updatedAt: created,
      });
      tx.set(aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config"), {
        userId: ALICE_UID,
        wrappedKey: "base64WrappedKeyValue==",
        salt: "base64Salt==",
        hasCustomPin: false,
        planType: "TRIAL_3M",
        trialStartMillis: trialStart,
        trialEndMillis: trialEnd,
        founderSlotNumber: 1,
        fontScaleLevel: 1,
        biometricEnabled: true,
        dailyReminderHour: 20,
        dailyReminderMinute: 30,
        createdAt: created,
        updatedAt: created,
      });
    })
  );

  // User cannot delete vault config to re-claim a trial slot
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").delete()
  );

  // User cannot increment trial counter a second time after vault exists
  await assertFails(
    aliceDb.collection("trial_program").doc("founders_10000").update({
      claimedCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").update({
      planType: "ANNUAL_5000",
      fontScaleLevel: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").update({
      wrappedKey: "newWrappedKey==",
      salt: "newSalt==",
      hasCustomPin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").update({
      planType: "FREE_HACK",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Authenticated owner: HealthRecord create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("health_records").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("health_records").doc("med_1").set({
      userId: ALICE_UID,
      recordType: "MEDICATION",
      dateKey: "2026-11-26",
      encryptedPayload: "ivAndCiphertextBase64Payload==",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("health_records").doc("med_1").update({
      dateKey: "2026-11-27",
      encryptedPayload: "updatedCiphertextBase64==",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("health_records").doc("med_2").set({
      id: "med_2",
      userId: ALICE_UID,
      recordType: "MEDICATION",
      dateKey: "2026-11-26",
      encryptedPayload: "cipher==",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("health_records").doc("med_1").delete()
  );
});

test("CaregiverShare: owner controls share, verified caregiver can read, unverified or stranger denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("caregiver_shares").doc("share_1").set({
      ownerUid: ALICE_UID,
      ownerName: "Alice",
      caregiverEmail: CAREGIVER_EMAIL,
      caregiverName: "Priya",
      caregiverPhone: "+919876543210",
      autoSmsOnMissed: true,
      recentHistory: ["2026-11-26 · Metformin 500mg · TAKEN"],
      upcomingAppointments: ["2026-12-01 · Dr. Rao · 10:30 AM"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner queries owned shares
  await assertSucceeds(
    aliceDb.collection("caregiver_shares").where("ownerUid", "==", ALICE_UID).get()
  );

  // Verified caregiver reads via email filter
  const verifiedCaregiverDb = testEnv.authenticatedContext(BOB_UID, {
    email: CAREGIVER_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    verifiedCaregiverDb.collection("caregiver_shares").where("caregiverEmail", "==", CAREGIVER_EMAIL).get()
  );
  await assertSucceeds(
    verifiedCaregiverDb.collection("caregiver_shares").doc("share_1").get()
  );

  // Caregiver cannot modify or delete senior's share record
  await assertFails(
    verifiedCaregiverDb.collection("caregiver_shares").doc("share_1").update({
      autoSmsOnMissed: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unverified email spoofing must be denied
  const spoofedDb = testEnv.authenticatedContext("stranger_99", {
    email: CAREGIVER_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofedDb.collection("caregiver_shares").where("caregiverEmail", "==", CAREGIVER_EMAIL).get()
  );

  // Unfiltered query must fail
  await assertFails(aliceDb.collection("caregiver_shares").get());
});
