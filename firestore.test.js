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

test("Unauthenticated user cannot read or write any portfolio data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("wallets").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallets")
      .doc("w-1")
      .set({
        name: "Hack",
        provider: "cash",
        balanceEgp: 100,
        dailyUsedEgp: 0,
        monthlyUsedEgp: 0,
        updatedAtIso: "2026-12-10T12:00:00Z",
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("Owner can create and update user profile and wallets; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      theme: "dark",
      localGoldPremiumPct: 0,
      autoRefreshSeconds: 60,
      seeded: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      theme: "light",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable userId mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject Bob reading/writing Alice's profile or wallets
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("wallets").get()
  );

  // Valid wallet create & partial update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallets")
      .doc("w-vodafone")
      .set({
        name: "فودافون كاش",
        provider: "vodafone_cash",
        phoneNumber: "01012457890",
        balanceEgp: 14850,
        dailyUsedEgp: 0,
        monthlyUsedEgp: 0,
        updatedAtIso: "2026-12-10T12:00:00Z",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallets")
      .doc("w-vodafone")
      .update({
        balanceEgp: 12000,
        dailyUsedEgp: 2850,
        monthlyUsedEgp: 2850,
        updatedAtIso: "2026-12-10T12:05:00Z",
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject shadow/ghost field or @DocumentId `id` field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallets")
      .doc("w-bad")
      .set({
        id: "w-bad",
        name: "Bad",
        provider: "cash",
        balanceEgp: 100,
        dailyUsedEgp: 0,
        monthlyUsedEgp: 0,
        updatedAtIso: "2026-12-10T12:00:00Z",
        createdAt: ts,
        updatedAt: ts,
      })
  );
});

test("Owner can manage gold, currencies, transactions, alerts, and cloud backups", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goldHoldings")
      .doc("g-1")
      .set({
        label: "سبيكة عيار 24",
        karat: "24",
        quantity: 10,
        avgBuyPriceEgp: 5300,
        purchasedAt: "2026-12-01",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("currencyHoldings")
      .doc("fx-1")
      .set({
        currency: "USD",
        amount: 1000,
        avgBuyRateEgp: 48.5,
        note: "ادخار",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("tx-1")
      .set({
        type: "transfer",
        category: "تحويل محفظة",
        title: "تحويل فودافون كاش",
        amountEgp: 1000,
        feeEgp: 5,
        walletId: "w-vodafone",
        recipientPhone: "01099887766",
        recipientProvider: "vodafone_cash",
        date: "2026-12-10T12:00:00Z",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("alertRules")
      .doc("rule-1")
      .set({
        asset: "GOLD_21K",
        condition: "pct_change",
        threshold: 2.0,
        baselinePriceEgp: 5228.1,
        enabled: true,
        createdAtIso: "2026-12-10T12:00:00Z",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("triggeredAlerts")
      .doc("alert-1")
      .set({
        ruleId: "rule-1",
        asset: "GOLD_21K",
        title: "تنبيه تغير كبير",
        message: "ارتفع سعر الذهب عيار 21 بنسبة 2.5%",
        previousPriceEgp: 5200,
        currentPriceEgp: 5330,
        changePct: 2.5,
        triggeredAt: "2026-12-10T12:10:00Z",
        read: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("triggeredAlerts")
      .doc("alert-1")
      .update({
        read: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("backups")
      .doc("bk-1")
      .set({
        name: "khaznaty-backup-2026-12-10.json",
        modifiedTime: "2026-12-10T12:00:00Z",
        theme: "dark",
        localGoldPremiumPct: 0,
        autoRefreshSeconds: 60,
        wallets: [{ id: "w-1", name: "كاش", provider: "cash", balanceEgp: 5000 }],
        goldHoldings: [],
        currencyHoldings: [],
        transactions: [],
        alertRules: [],
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("goldHoldings")
      .doc("g-future")
      .set({
        label: "Future",
        karat: "24",
        quantity: 1,
        avgBuyPriceEgp: 5000,
        purchasedAt: "2026-12-10",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: ts,
      })
  );
});
