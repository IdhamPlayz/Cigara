const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_idham";
const ADMIN_EMAIL = "idhamajja1122@gmail.com";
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

function adminFirestore() {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
}

function buildTenantProfile(uid, email, storeName = "Cigara Coffee and Eatery") {
  const now = Date.now();
  return {
    userId: uid,
    ownerEmail: email,
    storeName,
    createdAt: new Date(now - 2000),
    updatedAt: new Date(now - 1000),
  };
}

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
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("menus").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").set(buildMenuPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("subscription").doc("current").get()
  );
});

test("Cross-user isolation prevents Bob from listing /users or accessing Alice's store data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildTenantProfile(ALICE_UID, "alice@example.com"))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").set(buildMenuPayload(ALICE_UID))
  );

  // Regular users cannot list all tenant profiles
  await assertFails(bobDb.collection("users").orderBy("updatedAt", "desc").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("menus").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("menus").doc("m1").update({
      sellingPrice: 1000,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Email spoofing with unverified admin email is rejected; verified Admin can manage clients remotely", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const realAdminDb = adminFirestore();

  const sevenDaysMs = 7 * 24 * 60 * 60 * 1000;
  const thirtyDaysMs = 30 * 24 * 60 * 60 * 1000;

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildTenantProfile(ALICE_UID, "alice@example.com"))
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .set(buildSubscriptionPayload(ALICE_UID, sevenDaysMs, false))
  );

  // Unverified admin email spoof must be denied
  await assertFails(spoofedAdminDb.collection("users").orderBy("updatedAt", "desc").get());
  await assertFails(
    spoofedAdminDb.collection("users").doc(ALICE_UID).collection("subscription").doc("current").update({
      locked: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified Admin can list all stores, inspect subscriptions, and read menus/transactions for backups
  await assertSucceeds(realAdminDb.collection("users").orderBy("updatedAt", "desc").get());
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).collection("subscription").doc("current").get()
  );
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).collection("menus").get()
  );
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  // Spoofed unverified admin cannot read Alice's menus or transactions
  await assertFails(
    spoofedAdminDb.collection("users").doc(ALICE_UID).collection("menus").get()
  );
  await assertFails(
    spoofedAdminDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertSucceeds(
    realAdminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .update({
        planName: "Admin (+30 Hari)",
        locked: false,
        expiredAt: new Date(Date.now() + thirtyDaysMs),
        priceMonthly: 175000,
        lastServerSyncAt: new Date(Date.now() - 500),
        updatedAt: new Date(Date.now() - 500),
      })
  );
});

test("Subscription creation bounds trial duration and clients cannot alter admin pricing fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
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

  // Client cannot alter priceMonthly or adminWhatsapp directly
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("subscription")
      .doc("current")
      .update({
        priceMonthly: 0,
        updatedAt: new Date(Date.now() - 500),
      })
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

test("Transactions are allowed only when server subscription is active and unlocked (or Admin)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const realAdminDb = adminFirestore();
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

  // Admin suspends Alice's subscription
  await assertSucceeds(
    realAdminDb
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
    realAdminDb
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

test("Only Admin can mint vouchers; Store owners can redeem unused vouchers once", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const realAdminDb = adminFirestore();
  const now = Date.now();

  // Client self-minting a voucher MUST be rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("FREE-HACK").set({
      userId: ALICE_UID,
      code: "FREE-HACK",
      durationDays: 365,
      used: false,
      usedAtMs: 0,
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  // Admin creates voucher for Alice
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("CGR-2026-PRO").set({
      userId: ALICE_UID,
      code: "CGR-2026-PRO",
      durationDays: 30,
      used: false,
      usedAtMs: 0,
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  // Alice redeems single-use voucher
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

  // Regular user cannot delete vouchers
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vouchers").doc("CGR-2026-PRO").delete()
  );
});

test("Menu CRUD, Expense CRUD, and StoreSettings (without superAdminPin) obey schema rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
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

  // Expense create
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

  // StoreSettings create without superAdminPin succeeds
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
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  await assertSucceeds(
    settingsRef.update({
      storeName: "Cigara Coffee Lounge",
      taxPercent: 11,
      updatedAt: new Date(now - 500),
    })
  );
});

test("Cloud-synced cashier PIN hash updates work for owner and verified Admin; invalid hashes and other users fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const realAdminDb = adminFirestore();
  const now = Date.now();
  const validHash = "a".repeat(64);
  const resetHash = "b".repeat(64);

  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("store");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      storeName: "Cigara Cabang Barat",
      storeAddress: "Jl. Raya Barat",
      storePhone: "081200001111",
      cashierName: "Kasir Barat",
      receiptFooter: "Terima kasih",
      taxEnabled: true,
      taxPercent: 10,
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  // Owner syncs hashed cashier PIN
  await assertSucceeds(
    settingsRef.update({
      cashierPinHash: validHash,
      cashierPinLength: 6,
      cashierPinEnabled: true,
      cashierPinUpdatedAtMs: now - 400,
      updatedAt: new Date(now - 400),
    })
  );

  // Plaintext or malformed hash must fail
  await assertFails(
    settingsRef.update({
      cashierPinHash: "1234",
      cashierPinLength: 4,
      updatedAt: new Date(now - 300),
    })
  );

  // Out-of-range PIN length must fail
  await assertFails(
    settingsRef.update({
      cashierPinHash: validHash,
      cashierPinLength: 8,
      updatedAt: new Date(now - 300),
    })
  );

  // Cross-user (Bob) cannot modify Alice's cashier PIN
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("settings").doc("store").update({
      cashierPinHash: resetHash,
      cashierPinLength: 4,
      cashierPinEnabled: true,
      cashierPinUpdatedAtMs: now - 200,
      updatedAt: new Date(now - 200),
    })
  );

  // Verified Admin can remotely reset Alice's cashier PIN
  await assertSucceeds(
    realAdminDb.collection("users").doc(ALICE_UID).collection("settings").doc("store").update({
      cashierPinHash: resetHash,
      cashierPinLength: 4,
      cashierPinEnabled: true,
      cashierPinUpdatedAtMs: now - 100,
      updatedAt: new Date(now - 100),
    })
  );
});

test("Verified Admin has read-only access to branch expenses for live profit monitoring", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const realAdminDb = adminFirestore();
  const now = Date.now();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_mon").set({
      userId: ALICE_UID,
      title: "Biji Kopi Arabika 1kg",
      category: "Bahan Baku",
      amount: 185000,
      notes: "Stok pagi",
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );

  // Admin can read/list for live net profit monitoring
  await assertSucceeds(realAdminDb.collection("users").doc(ALICE_UID).collection("expenses").get());
  await assertSucceeds(realAdminDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_mon").get());

  // Admin cannot mutate or delete client expenses
  await assertFails(
    realAdminDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_mon").update({
      amount: 0,
      updatedAt: new Date(now - 500),
    })
  );
  await assertFails(
    realAdminDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_mon").delete()
  );

  // Other clients still cannot read Alice's expenses
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("expenses").get());
});

test("Shared cloud Kasir Utama allows Admin-authorized members and blocks strangers", async () => {
  const realAdminDb = adminFirestore();
  const kasirDb = testEnv.authenticatedContext("kasir_uid_1", {
    email: "kasir1@example.com",
    email_verified: true,
  }).firestore();
  const strangerDb = testEnv.authenticatedContext("stranger_uid", {
    email: "stranger@example.com",
    email_verified: true,
  }).firestore();
  const mainId = "local_pin_cashier";
  const memberKey = "c".repeat(64);
  const now = Date.now();
  const sevenDaysMs = 7 * 24 * 60 * 60 * 1000;

  await assertSucceeds(
    realAdminDb.collection("users").doc(mainId).set({
      userId: mainId,
      ownerEmail: "Kasir Utama (Cloud Multi-Device)",
      storeName: "CIGARA - COFFEE AND EATERY",
      authorizedEmails: ["kasir1@example.com"],
      createdAt: new Date(now - 2000),
      updatedAt: new Date(now - 1000),
    })
  );
  await assertSucceeds(
    realAdminDb.collection("users").doc(mainId).collection("members").doc(memberKey).set({
      userId: mainId,
      email: "kasir1@example.com",
      memberId: memberKey,
      createdAt: new Date(now - 1000),
    })
  );
  await assertSucceeds(
    realAdminDb.collection("users").doc(mainId).collection("subscription").doc("current")
      .set(buildSubscriptionPayload(mainId, sevenDaysMs, false))
  );

  // Authorized kasir can check membership, read store, add menus, and record transactions
  await assertSucceeds(kasirDb.collection("users").doc(mainId).collection("members").doc(memberKey).get());
  await assertSucceeds(kasirDb.collection("users").doc(mainId).get());
  await assertSucceeds(kasirDb.collection("users").doc(mainId).collection("menus").doc("m_main").set(buildMenuPayload(mainId)));
  await assertSucceeds(kasirDb.collection("users").doc(mainId).collection("transactions").doc("tx_main").set(buildTransactionPayload(mainId)));

  // Authorized kasir cannot alter authorizedEmails or list other members
  await assertFails(
    kasirDb.collection("users").doc(mainId).update({
      authorizedEmails: ["kasir1@example.com", "hacker@example.com"],
      updatedAt: new Date(now - 500),
    })
  );
  await assertFails(kasirDb.collection("users").doc(mainId).collection("members").get());

  // Stranger cannot read main store, member doc, menus, or transactions
  await assertFails(strangerDb.collection("users").doc(mainId).get());
  await assertFails(strangerDb.collection("users").doc(mainId).collection("members").doc(memberKey).get());
  await assertFails(strangerDb.collection("users").doc(mainId).collection("menus").get());
  await assertFails(strangerDb.collection("users").doc(mainId).collection("transactions").doc("tx_str").set(buildTransactionPayload(mainId)));

  // Admin lock blocks new transactions on Kasir Utama across all authorized devices
  await assertSucceeds(
    realAdminDb.collection("users").doc(mainId).collection("subscription").doc("current").update({
      locked: true,
      updatedAt: new Date(now - 400),
    })
  );
  await assertFails(
    kasirDb.collection("users").doc(mainId).collection("transactions").doc("tx_locked").set(buildTransactionPayload(mainId))
  );
});
