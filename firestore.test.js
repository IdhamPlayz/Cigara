const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_store_1";
const BOB_UID = "bob_store_2";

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

function buildSubscriptionPayload(uid, expiredOffsetMs, locked = false) {
  const now = Date.now();
  return {
    userId: uid,
    planName: "Trial 7 Hari",
    locked,
    expiredAt: new Date(now + expiredOffsetMs),
    lastServerSyncAt: new Date(now - 1000),
    priceMonthly: 150000,
    priceQuarterly: 400000,
    adminWhatsapp: "6281234567890",
    adminBankInfo: "BCA 8830-1122-9900 a.n. Cigara Tech",
    createdAt: new Date(now - 2000),
    updatedAt: new Date(now - 1000),
  };
}

function buildMenuPayload(uid, overrides = {}) {
  const now = Date.now();
  return {
    userId: uid,
    name: "Cigara Signature Latte",
    category: "Kopi",
    costPrice: 12000,
    sellingPrice: 28000,
    stock: 25,
    imageUri: "",
    available: true,
    createdAt: new Date(now - 2000),
    updatedAt: new Date(now - 1000),
    ...overrides,
  };
}

function buildTransactionPayload(uid) {
  const now = Date.now();
  return {
    userId: uid,
    receiptNumber: "CGR-20261119-001",
    cashierName: "Kasir Utama",
    orderType: "Dine-In",
    tableNumber: "Meja 04",
    paymentMethod: "Tunai",
    items: [
      {
        menuId: "menu_1",
        name: "Cigara Signature Latte",
        quantity: 2,
        unitPrice: 28000,
        unitCost: 12000,
        note: "less sugar",
      },
    ],
    subtotal: 56000,
    discountAmount: 0,
    discountLabel: "",
    taxAmount: 5600,
    totalAmount: 61600,
    totalCost: 24000,
    cashReceived: 100000,
    changeAmount: 38400,
    createdAt: new Date(now - 1000),
  };
}

test("Unauthenticated users are completely denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("menus").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").set(buildMenuPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("subscription").doc("current").get()
  );
});

test("Cross-user isolation prevents Bob from reading or writing Alice's store data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").set(buildMenuPayload(ALICE_UID))
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("menus").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").update({
      sellingPrice: 1000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Subscription creation bounds trial duration and rejects client clock spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sevenDaysMs = 7 * 24 * 60 * 60 * 1000;
  const thirtyDaysMs = 30 * 24 * 60 * 60 * 1000;

  // Forging a 30-day initial trial on create must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .set(buildSubscriptionPayload(ALICE_UID, thirtyDaysMs, false))
  );

  // Valid 7-day trial succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .set(buildSubscriptionPayload(ALICE_UID, sevenDaysMs, false))
  );

  // Valid probeServerTime update succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .update({
        lastServerSyncAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Tampered future lastServerSyncAt fails
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .update({
        lastServerSyncAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() - 500),
      })
  );
});

test("Transactions are allowed only when server subscription is active and unlocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sevenDaysMs = 7 * 24 * 60 * 60 * 1000;

  // Active subscription
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .set(buildSubscriptionPayload(ALICE_UID, sevenDaysMs, false))
  );

  // Transaction succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_1")
      .set(buildTransactionPayload(ALICE_UID))
  );

  // Suspend subscription
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .update({
        locked: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Transaction while locked MUST be rejected by server rules
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_2")
      .set(buildTransactionPayload(ALICE_UID))
  );

  // Unlock but expire in the past
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .update({
        locked: false,
        expiredAt: new Date(Date.now() - 60000),
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Transaction while expired MUST be rejected by server rules
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx_3")
      .set(buildTransactionPayload(ALICE_UID))
  );
});

test("Menu CRUD, Expense CRUD, and single-use Voucher redemption enforce strict schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = Date.now();

  // Reject ghost 'id' field on menu create (matches @DocumentId)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("menus")
      .doc("m_bad")
      .set({ id: "m_bad", ...buildMenuPayload(ALICE_UID) })
  );

  // Valid menu create and partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("menus").doc("m_1").set(buildMenuPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("menus").doc("m_1").update({
      stock: 23,
      updatedAt: new Date(now - 500),
    })
  );

  // Expense create & update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").set({
      userId: ALICE_UID,
      title: "Es Batu Kristal",
      category: "Bahan Baku",
      amount: 45000,
      notes: "2 karung",
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  // Voucher create & single-use redemption
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("CGR-2026-PRO").set({
      userId: ALICE_UID,
      code: "CGR-2026-PRO",
      durationDays: 30,
      used: false,
      usedAtMs: 0,
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("CGR-2026-PRO").update({
      used: true,
      usedAtMs: now,
      updatedAt: new Date(now - 500),
    })
  );

  // Re-using an already used voucher must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("CGR-2026-PRO").update({
      used: true,
      usedAtMs: now + 1000,
      updatedAt: new Date(now - 300),
    })
  );
});

test("Store settings update without PIN and dedicated Super Admin PIN update both obey schema rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = Date.now();
  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("store");

  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      storeName: "Cigara Coffee and Eatery",
      storeAddress: "Jl. Pesisir Tropis No. 18",
      storePhone: "0812-3456-7890",
      cashierName: "Kasir Utama",
      receiptFooter: "Terima kasih",
      taxEnabled: true,
      taxPercent: 10,
      superAdminPin: "202688",
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  // Store settings save without touching superAdminPin succeeds
  await assertSucceeds(
    settingsRef.update({
      storeName: "Cigara Coffee Lounge",
      taxPercent: 11,
      updatedAt: new Date(now - 500),
    })
  );

  // Dedicated Super Admin password/PIN update succeeds for 4-20 chars
  await assertSucceeds(
    settingsRef.update({
      superAdminPin: "CigaraAdmin#99",
      updatedAt: new Date(now - 300),
    })
  );

  // Too-short PIN (< 4 chars) must fail
  await assertFails(
    settingsRef.update({
      superAdminPin: "123",
      updatedAt: new Date(now - 100),
    })
  );
});
