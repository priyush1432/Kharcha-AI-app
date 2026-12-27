const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";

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

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("transactions").doc("t1").set({
      userId: ALICE_UID,
      amount: 250,
      type: "EXPENSE",
      category: "Food",
      dateEpochMillis: Date.now() - 1000,
      paymentMethod: "UPI",
      merchant: "Swiggy",
      notes: "Dinner",
      recurring: false,
      recurringFrequency: "NONE",
      demoSeed: false,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("UserProfile: owner create/read/update works; cross-user & listing denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Priya Sharma",
      email: "priya@example.com",
      currencyCode: "INR",
      monthlyTotalBudget: 50000,
      budgetAlertsEnabled: true,
      preferredLanguage: "ENGLISH",
      demoDataLoaded: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      monthlyTotalBudget: 60000,
      preferredLanguage: "HINGLISH",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read/update denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" })
  );
  // Collection listing denied
  await assertFails(aliceDb.collection("users").get());
  // Future timestamp denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Transactions: valid CRUD, partial update, negative tests (id field, ghost field, cross-user)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      amount: 450.5,
      type: "EXPENSE",
      category: "Food",
      dateEpochMillis: Date.now() - 86400000,
      paymentMethod: "UPI",
      merchant: "Zomato",
      notes: "Lunch order",
      recurring: false,
      recurringFrequency: "NONE",
      receiptUri: "content://media/picker/123",
      demoSeed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Subcollection list succeeds for owner (including empty collection)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").update({
      amount: 500,
      notes: "Updated lunch",
      updatedAt: pastDate(1000),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_2").set({
      id: "tx_2",
      userId: ALICE_UID,
      amount: 200,
      type: "EXPENSE",
      category: "Travel",
      dateEpochMillis: Date.now(),
      paymentMethod: "CASH",
      merchant: "Auto",
      notes: "",
      recurring: false,
      recurringFrequency: "NONE",
      demoSeed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject zero or negative amount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_3").set({
      userId: ALICE_UID,
      amount: 0,
      type: "EXPENSE",
      category: "Food",
      dateEpochMillis: Date.now(),
      paymentMethod: "UPI",
      merchant: "Test",
      notes: "",
      recurring: false,
      recurringFrequency: "NONE",
      demoSeed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").update({
      createdAt: pastDate(200),
      updatedAt: pastDate(200),
    })
  );

  // Cross-user read/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").delete()
  );
});

test("Budgets, Categories, Goals, Contributions, and AI messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);

  // Budget
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("budgets").doc("b_food").set({
      userId: ALICE_UID,
      category: "Food",
      monthlyLimit: 8000,
      alertThresholdPercent: 80,
      demoSeed: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("budgets").doc("b_bad").set({
      userId: ALICE_UID,
      category: "Food",
      monthlyLimit: 8000,
      alertThresholdPercent: 20, // Below 50
      demoSeed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Custom Category
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("categories").doc("cat_pets").set({
      userId: ALICE_UID,
      name: "Pets",
      type: "EXPENSE",
      colorHex: "#10B981",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Goal & Contribution
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("goals").doc("goal_1").set({
      userId: ALICE_UID,
      name: "Emergency Fund",
      targetAmount: 100000,
      savedAmount: 25000,
      targetDateEpochMillis: Date.now() + 86400000 * 90,
      notes: "6 months buffer",
      demoSeed: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goals")
      .doc("goal_1")
      .collection("contributions")
      .doc("c_1")
      .set({
        userId: ALICE_UID,
        goalId: "goal_1",
        amount: 5000,
        note: "Salary savings",
        contributedAtEpochMillis: Date.now() - 1000,
        createdAt: created,
      })
  );
  // Contributions are append-only
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goals")
      .doc("goal_1")
      .collection("contributions")
      .doc("c_1")
      .update({ amount: 9999 })
  );

  // AI Message
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      content: "Where did I spend the most this month?",
      language: "ENGLISH",
      createdAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ai_messages").doc("msg_1").update({
      content: "Tampered",
    })
  );
});
