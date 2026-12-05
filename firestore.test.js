const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_tw_123";
const BOB_UID = "bob_tw_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCardPayload(uid, nowOffsetMs = 2000) {
  const ts = new Date(Date.now() - nowOffsetMs);
  return {
    userId: uid,
    brandId: "seven_eleven",
    brandName: "7-ELEVEN",
    title: "雲端開心卡 $500",
    cardNumber: "7110928374651029",
    pinCode: "8842",
    barcodeFormat: "CODE_128",
    initialBalance: 500,
    remainingBalance: 500,
    sourcePlatform: "momo",
    sourceUrl: "https://example.com/voucher/711",
    expiresAtMillis: Date.now() + 86400000 * 90,
    status: "ACTIVE",
    pinned: false,
    notes: "momo 雙11 活動購入",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validTransactionPayload(uid, cardId, nowOffsetMs = 1500) {
  return {
    userId: uid,
    cardId: cardId,
    type: "SPEND",
    amount: 65,
    balanceAfter: 435,
    note: "大杯冰美式 + 茶葉蛋",
    createdAt: new Date(Date.now() - nowOffsetMs),
  };
}

function validShareLogPayload(uid, cardId, nowOffsetMs = 1200) {
  return {
    userId: uid,
    cardId: cardId,
    cardTitle: "雲端開心卡 $500",
    brandName: "7-ELEVEN",
    receiptCode: "SHR-20261201-A7F3",
    recipientName: "王小明",
    recipientContact: "LINE: ming_tw",
    channel: "LINE",
    sharedScope: "FULL_TRANSFER",
    balanceAtShare: 500,
    includedPin: true,
    cardNumberMasked: "7110 •••• 1029",
    note: "聚餐拆帳轉贈",
    createdAt: new Date(Date.now() - nowOffsetMs),
  };
}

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

test("Unauthenticated user: denied all reads and writes on cards, transactions, and share_logs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/cards`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/cards`).doc("card_1").set(validCardPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/cards/card_1/transactions`).get()
  );
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/cards/card_1/share_logs`).get()
  );
});

test("Authenticated owner: valid Kotlin card create, list, partial update, pin toggle, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cardsCol = aliceDb.collection("users").doc(ALICE_UID).collection("cards");

  await assertSucceeds(cardsCol.get());
  await assertSucceeds(cardsCol.doc("card_711").set(validCardPayload(ALICE_UID, 10000)));
  await assertSucceeds(cardsCol.doc("card_711").get());
  await assertSucceeds(cardsCol.get());

  await assertSucceeds(
    cardsCol.doc("card_711").update({
      remainingBalance: 435,
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    cardsCol.doc("card_711").update({
      pinned: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(cardsCol.doc("card_711").delete());

  // Dual-barcode 7-ELEVEN gift card create, update, and validation
  await assertSucceeds(
    cardsCol.doc("card_711_dual").set({
      ...validCardPayload(ALICE_UID, 10000),
      secondaryBarcode: "998877665544",
      secondaryBarcodeFormat: "CODE_39",
    })
  );
  await assertSucceeds(
    cardsCol.doc("card_711_dual").update({
      secondaryBarcode: "112233445566",
      secondaryBarcodeFormat: "CODE_128",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    cardsCol.doc("card_711_bad_fmt").set({
      ...validCardPayload(ALICE_UID, 10000),
      secondaryBarcode: "123456",
      secondaryBarcodeFormat: "INVALID_FMT",
    })
  );

  // Item-count redemption voucher (e.g., 茶葉蛋 1顆) succeeds, invalid voucherType fails
  await assertSucceeds(
    cardsCol.doc("card_711_egg").set({
      ...validCardPayload(ALICE_UID, 10000),
      title: "7-ELEVEN 茶葉蛋兌換券",
      voucherType: "ITEM_COUNT",
      unitLabel: "顆",
      initialBalance: 1,
      remainingBalance: 1,
    })
  );
  await assertFails(
    cardsCol.doc("card_711_bad_vtype").set({
      ...validCardPayload(ALICE_UID, 10000),
      voucherType: "POINTS",
      unitLabel: "點",
    })
  );
});

test("Cross-user isolation: Alice cannot access Bob's cards or share logs", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("cards")
      .doc("bob_card")
      .set(validCardPayload(BOB_UID, 10000));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("cards")
      .doc("bob_card")
      .collection("share_logs")
      .doc("log_1")
      .set(validShareLogPayload(BOB_UID, "bob_card", 5000));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobCards = aliceDb.collection("users").doc(BOB_UID).collection("cards");

  await assertFails(bobCards.get());
  await assertFails(bobCards.doc("bob_card").get());
  await assertFails(bobCards.doc("bob_card").collection("share_logs").get());
  await assertFails(bobCards.doc("bob_card").collection("share_logs").doc("log_1").get());
});

test("Transactions subcollection: enforces parent gate and append-only immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cardsCol = aliceDb.collection("users").doc(ALICE_UID).collection("cards");

  await assertFails(
    cardsCol
      .doc("missing_card")
      .collection("transactions")
      .doc("tx_1")
      .set(validTransactionPayload(ALICE_UID, "missing_card"))
  );

  await assertSucceeds(cardsCol.doc("card_fami").set(validCardPayload(ALICE_UID, 10000)));

  const txCol = cardsCol.doc("card_fami").collection("transactions");
  await assertSucceeds(txCol.doc("tx_1").set(validTransactionPayload(ALICE_UID, "card_fami")));
  await assertSucceeds(txCol.get());
  await assertFails(txCol.doc("tx_1").update({ amount: 1 }));
});

test("ShareLogs subcollection: enforces parent gate, schema validation, append-only tamper resistance, and future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cardsCol = aliceDb.collection("users").doc(ALICE_UID).collection("cards");

  // Orphan share log without parent card fails
  await assertFails(
    cardsCol
      .doc("ghost_card")
      .collection("share_logs")
      .doc("log_orphan")
      .set(validShareLogPayload(ALICE_UID, "ghost_card"))
  );

  await assertSucceeds(cardsCol.doc("card_share").set(validCardPayload(ALICE_UID, 10000)));
  const logsCol = cardsCol.doc("card_share").collection("share_logs");

  // Empty list succeeds
  await assertSucceeds(logsCol.get());

  // Valid create succeeds
  await assertSucceeds(logsCol.doc("log_1").set(validShareLogPayload(ALICE_UID, "card_share")));
  await assertSucceeds(logsCol.doc("log_1").get());
  await assertSucceeds(logsCol.get());

  // Immutable: editing a share log is strictly denied (dispute protection)
  await assertFails(logsCol.doc("log_1").update({ balanceAtShare: 0 }));
  await assertFails(logsCol.doc("log_1").update({ recipientName: "Tampered" }));

  // Invalid channel or empty recipientName or shadow field or future timestamp rejected
  await assertFails(
    logsCol.doc("log_bad_ch").set({
      ...validShareLogPayload(ALICE_UID, "card_share"),
      channel: "TELEGRAM",
    })
  );
  await assertFails(
    logsCol.doc("log_empty_recipient").set({
      ...validShareLogPayload(ALICE_UID, "card_share"),
      recipientName: "",
    })
  );
  await assertFails(
    logsCol.doc("log_shadow").set({
      ...validShareLogPayload(ALICE_UID, "card_share"),
      extraField: true,
    })
  );
  await assertFails(
    logsCol.doc("log_future").set({
      ...validShareLogPayload(ALICE_UID, "card_share"),
      createdAt: new Date(Date.now() + 60000),
    })
  );
});
