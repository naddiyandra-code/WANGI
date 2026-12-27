const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

const ts = () => new Date(Date.now() - 2000);
const futureTs = () => new Date(Date.now() + 60000);

test("Unauthenticated users cannot read or write user data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("accounts").doc("acc1").set({
      userId: ALICE_UID,
      name: "BCA",
      s0: 500000,
      createdAt: ts(),
      updatedAt: ts(),
    })
  );
});

test("User settings create, partial update, and cross-user isolation", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = ts();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      pd: 25,
      pctM: 50,
      pctH: 20,
      pctD: 20,
      sejak: "",
      bk: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      pd: 1,
      bk: "2026-12-27",
      updatedAt: ts(),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ pd: 5, updatedAt: ts() }));
  // Cannot list /users collection
  await assertFails(alice.collection("users").get());
  // Future timestamp rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({ pd: 10, updatedAt: futureTs() })
  );
  // Immutable createdAt cannot be mutated
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({ createdAt: ts(), updatedAt: ts() })
  );
});

test("Accounts, adjustments, and transfers validate schema and ownership", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = ts();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_bca").set({
      userId: ALICE_UID,
      name: "BCA",
      s0: 1500000,
      adj: 0,
      cekAt: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_cash").set({
      userId: ALICE_UID,
      name: "Tunai",
      s0: 250000,
      adj: 0,
      cekAt: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // List works for owner, denied for other user
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("accounts").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("accounts").get());

  // DocumentId `id` field forbidden in payload
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("accounts").doc("acc_bad").set({
      id: "acc_bad",
      userId: ALICE_UID,
      name: "Bad",
      s0: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Dated adjustment
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("adjustments").doc("adj_1").set({
      userId: ALICE_UID,
      accountId: "acc_bca",
      d: "2026-12-20",
      h: "14:30",
      a: -15000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid transfer & invalid same-account transfer
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("transfers").doc("tr_1").set({
      userId: ALICE_UID,
      d: "2026-12-21",
      h: "09:15",
      from: "acc_bca",
      to: "acc_cash",
      a: 200000,
      fee: 2500,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("transfers").doc("tr_same").set({
      userId: ALICE_UID,
      d: "2026-12-21",
      h: "09:15",
      from: "acc_bca",
      to: "acc_bca",
      a: 10000,
      fee: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Transactions, liabilities, liabilityRecords, savings, receivables, recurring, budgets", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = ts();
  const u = alice.collection("users").doc(ALICE_UID);

  await assertSucceeds(
    u.collection("transactions").doc("tx_1").set({
      userId: ALICE_UID,
      d: "2026-12-27",
      h: "12:15",
      t: "out",
      c: "Makan",
      a: 35000,
      n: "Nasi Padang",
      via: "QRIS",
      ac: "acc_bca",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Shadow ghost field rejected
  await assertFails(
    u.collection("transactions").doc("tx_ghost").set({
      userId: ALICE_UID,
      d: "2026-12-27",
      t: "out",
      c: "Makan",
      a: 10000,
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    u.collection("transactions").doc("tx_1").update({
      a: 40000,
      n: "Nasi Padang + Es Teh",
      updatedAt: ts(),
    })
  );

  // Liability + per-month record
  await assertSucceeds(
    u.collection("liabilities").doc("ob_1").set({
      userId: ALICE_UID,
      k: "cicilan",
      n: "Laptop",
      a: 750000,
      day: 10,
      start: "2026-10",
      tenor: 12,
      paidN: 2,
      sisa: 0,
      rate: 0.0,
      ac: "acc_bca",
      via: "Autodebet",
      note: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    u.collection("liabilityRecords").doc("ob_1_2026-12").set({
      userId: ALICE_UID,
      obId: "ob_1",
      ym: "2026-12",
      paidTxId: "tx_1",
      paidAmount: 750000,
      due: "2026-12-10",
      amt: 750000,
      via: "Autodebet",
      ac: "acc_bca",
      note: "Bulan 3",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Savings goal
  await assertSucceeds(
    u.collection("savings").doc("sv_1").set({
      userId: ALICE_UID,
      n: "Dana Darurat",
      target: 10000000,
      s0: 2000000,
      dl: "2027-12",
      ac: "acc_bca",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Receivable + payment
  await assertSucceeds(
    u.collection("receivables").doc("pi_1").set({
      userId: ALICE_UID,
      n: "Budi",
      total: 500000,
      d: "2026-12-01",
      due: "2027-01-15",
      plan: 250000,
      note: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    u.collection("receivablePayments").doc("pay_1").set({
      userId: ALICE_UID,
      piId: "pi_1",
      d: "2026-12-20",
      a: 250000,
      txId: "tx_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Recurring rule
  await assertSucceeds(
    u.collection("recurring").doc("rc_1").set({
      userId: ALICE_UID,
      t: "in",
      n: "Gaji kantor",
      a: 8000000,
      day: 25,
      start: "2026-12",
      c: "Gaji",
      via: "Transfer Bank",
      ac: "acc_bca",
      skipYms: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Budget
  await assertSucceeds(
    u.collection("budgets").doc("bud_makan").set({
      userId: ALICE_UID,
      category: "Makan",
      limit: 2000000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(u.collection("budgets").doc("bud_makan").delete());
});
