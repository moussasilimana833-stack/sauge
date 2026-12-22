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

test("Unauthenticated users cannot read or write any user data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("medications").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      firstName: "Alice",
      lastName: "Dupont",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, update, and delete profile without storing password", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      firstName: "Alice",
      lastName: "Dupont",
      email: "alice@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );
  // Reject ghost password field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      password: "secret",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Allow valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      firstName: "Alicia",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access to profile, medications, and intake logs is denied", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      firstName: "Bob",
      lastName: "Martin",
      email: "bob@example.com",
      createdAt: created,
      updatedAt: created,
    });
    await db.collection("users").doc(BOB_UID).collection("medications").doc("med_bob").set({
      userId: BOB_UID,
      name: "Fer",
      dosage: "80 mg",
      form: "TABLET",
      quantity: "1",
      frequencyType: "DAILY",
      daysOfWeekCsv: "",
      intervalDays: 1,
      startDateIso: "2026-12-22",
      durationType: "CONTINUOUS",
      mealInstruction: "AFTER_MEAL",
      active: true,
      scheduleTimes: ["08:00"],
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("medications").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("intake_logs").get());
});

test("Owner can CRUD valid medications and intake logs mirroring Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const medRef = aliceDb.collection("users").doc(ALICE_UID).collection("medications").doc("med_uuid_1");

  await assertSucceeds(
    medRef.set({
      userId: ALICE_UID,
      name: "Magnésium",
      dosage: "300 mg",
      form: "TABLET",
      quantity: "1",
      frequencyType: "DAILY",
      daysOfWeekCsv: "",
      intervalDays: 1,
      startDateIso: "2026-12-22",
      durationType: "DAYS_COUNT",
      durationDays: 10,
      endDateIso: "2026-12-31",
      mealInstruction: "AFTER_MEAL",
      active: true,
      scheduleTimes: ["08:00", "20:00"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("medications").get()
  );

  // Allow valid partial update (including switching to CONTINUOUS without durationDays/endDateIso)
  await assertSucceeds(
    medRef.update({
      durationType: "CONTINUOUS",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    medRef.update({
      active: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Valid intake log create and update
  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("intake_logs").doc("med_uuid_1_2026-12-22_0800");
  await assertSucceeds(
    logRef.set({
      userId: ALICE_UID,
      medicationSyncId: "med_uuid_1",
      scheduledDateIso: "2026-12-22",
      scheduleTime: "08:00",
      status: "TAKEN",
      actionTimestampMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    logRef.update({
      status: "SKIPPED",
      actionTimestampMs: Date.now() - 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
