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
const CHARLIE_UID = "charlie_tw_789";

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

function validTransactionPayload(uid, cardId, nowOffsetMs = 1500, actorName = undefined) {
  const base = {
    userId: uid,
    cardId: cardId,
    type: "SPEND",
    amount: 65,
    balanceAfter: 435,
    note: "大杯冰美式 + 茶葉蛋",
    createdAt: new Date(Date.now() - nowOffsetMs),
  };
  if (actorName !== undefined) {
    base.actorName = actorName;
  }
  return base;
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

function validSharedWalletPayload(ownerUid, inviteCode = "TW8K4M9P", nowOffsetMs = 5000) {
  const ts = new Date(Date.now() - nowOffsetMs);
  return {
    name: "家庭共用票夾",
    ownerId: ownerUid,
    inviteCode: inviteCode,
    memberUids: [ownerUid],
    memberNames: { [ownerUid]: "Alice" },
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user: denied all reads and writes on personal and shared collections", async () => {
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
  await assertFails(unauthDb.collection("shared_wallets").get());
  await assertFails(unauthDb.collection("wallet_invites").doc("TW8K4M9P").get());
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

test("Cross-user isolation: Alice cannot access Bob's personal cards or share logs", async () => {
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
  await assertSucceeds(txCol.doc("tx_1").set(validTransactionPayload(ALICE_UID, "card_fami", 1500, "Alice")));
  await assertSucceeds(txCol.get());
  await assertFails(txCol.doc("tx_1").update({ amount: 1 }));
});

test("ShareLogs subcollection: enforces parent gate, schema validation, append-only tamper resistance, and future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cardsCol = aliceDb.collection("users").doc(ALICE_UID).collection("cards");

  await assertFails(
    cardsCol
      .doc("ghost_card")
      .collection("share_logs")
      .doc("log_orphan")
      .set(validShareLogPayload(ALICE_UID, "ghost_card"))
  );

  await assertSucceeds(cardsCol.doc("card_share").set(validCardPayload(ALICE_UID, 10000)));
  const logsCol = cardsCol.doc("card_share").collection("share_logs");

  await assertSucceeds(logsCol.get());
  await assertSucceeds(logsCol.doc("log_1").set(validShareLogPayload(ALICE_UID, "card_share")));
  await assertSucceeds(logsCol.doc("log_1").get());
  await assertSucceeds(logsCol.get());

  await assertFails(logsCol.doc("log_1").update({ balanceAtShare: 0 }));
  await assertFails(logsCol.doc("log_1").update({ recipientName: "Tampered" }));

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

test("Shared wallets: atomic create + invite, invite-only join, real-time member collaboration, and instant revocation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const walletId = "family_wallet_01";
  const inviteCode = "TW8K4M9P";
  const created = new Date(Date.now() - 5000);

  // 1. Alice atomically creates SharedWallet + WalletInvite in a single batch
  const createBatch = aliceDb.batch();
  createBatch.set(
    aliceDb.collection("shared_wallets").doc(walletId),
    validSharedWalletPayload(ALICE_UID, inviteCode, 5000)
  );
  createBatch.set(aliceDb.collection("wallet_invites").doc(inviteCode), {
    walletId: walletId,
    ownerId: ALICE_UID,
    walletName: "家庭共用票夾",
    createdAt: created,
  });
  await assertSucceeds(createBatch.commit());

  // 2. Query enforcement: unfiltered list on shared_wallets & any list on wallet_invites must fail
  await assertFails(aliceDb.collection("shared_wallets").get());
  await assertFails(bobDb.collection("wallet_invites").get());
  await assertSucceeds(
    aliceDb.collection("shared_wallets").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // 3. Alice adds a card to the shared wallet
  await assertSucceeds(
    aliceDb
      .collection("shared_wallets")
      .doc(walletId)
      .collection("cards")
      .doc("shared_card_1")
      .set(validCardPayload(ALICE_UID, 4000))
  );

  // 4. Non-member Bob cannot read wallet or cards before joining
  await assertFails(bobDb.collection("shared_wallets").doc(walletId).get());
  await assertFails(
    bobDb.collection("shared_wallets").doc(walletId).collection("cards").get()
  );

  // 5. Bob looks up the exact inviteCode and joins the shared wallet (cannot hijack ownerId or kick Alice)
  await assertSucceeds(bobDb.collection("wallet_invites").doc(inviteCode).get());
  await assertFails(
    bobDb.collection("shared_wallets").doc(walletId).update({
      ownerId: BOB_UID,
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("shared_wallets").doc(walletId).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 6. Now Bob can list/read shared cards, deduct balance, and write a transaction with actorName
  await assertSucceeds(
    bobDb.collection("shared_wallets").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("shared_wallets").doc(walletId).collection("cards").get()
  );
  const spendBatch = bobDb.batch();
  spendBatch.update(
    bobDb.collection("shared_wallets").doc(walletId).collection("cards").doc("shared_card_1"),
    {
      remainingBalance: 435,
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 800),
    }
  );
  spendBatch.set(
    bobDb
      .collection("shared_wallets")
      .doc(walletId)
      .collection("cards")
      .doc("shared_card_1")
      .collection("transactions")
      .doc("tx_bob_1"),
    validTransactionPayload(BOB_UID, "shared_card_1", 800, "Bob")
  );
  await assertSucceeds(spendBatch.commit());

  // 7. Charlie (not a member) still cannot access anything
  await assertFails(
    charlieDb.collection("shared_wallets").doc(walletId).collection("cards").get()
  );

  // 8. Non-owner Bob cannot delete the shared wallet or kick Alice
  await assertFails(bobDb.collection("shared_wallets").doc(walletId).delete());
  await assertFails(
    bobDb.collection("shared_wallets").doc(walletId).update({
      memberUids: [BOB_UID],
      memberNames: { [BOB_UID]: "Bob" },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 9. Owner Alice removes Bob -> Bob immediately loses access to cards & transactions
  await assertSucceeds(
    aliceDb.collection("shared_wallets").doc(walletId).update({
      memberUids: [ALICE_UID],
      memberNames: { [ALICE_UID]: "Alice" },
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    bobDb.collection("shared_wallets").doc(walletId).collection("cards").get()
  );
  await assertFails(
    bobDb
      .collection("shared_wallets")
      .doc(walletId)
      .collection("cards")
      .doc("shared_card_1")
      .collection("transactions")
      .get()
  );
});

test("Zero-knowledge E2EE vault config, wrapped wallet keys, and ciphertext card payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 3000);

  const validVaultConfig = {
    version: 1,
    kdf: "PBKDF2_SHA256",
    iterations: 120000,
    salt: "ABCDEFGHIJKLMNOPQRSTUV",
    wrappedMasterKey: "encWrappedMasterKeyBase64UrlPayloadWithIvAndTag1234567890ABCDEF",
    createdAt: ts,
    updatedAt: ts,
  };

  // Owner can create & read /users/{uid}/vault/config, cannot list /vault or use wrong docId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").set(validVaultConfig)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").get()
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("vault").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault").doc("other").set(validVaultConfig)
  );

  // Weak PBKDF2 iteration count rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vault")
      .doc("config")
      .set({ ...validVaultConfig, iterations: 1000 })
  );

  // Bob & unauthenticated users cannot read or overwrite Alice's vault config
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vault").doc("config").get()
  );

  // Owner can store & list wrapped shared-wallet keys; Bob cannot access Alice's keys
  const wrappedKeyPayload = {
    walletId: "family_wallet_01",
    wrappedKey: "wrappedWalletKeyBase64UrlWithIvAndGcmTag1234567890ABCDEFGHIJ",
    updatedAt: ts,
  };
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("wallet_keys")
      .doc("family_wallet_01")
      .set(wrappedKeyPayload)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallet_keys").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("wallet_keys").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("wallet_keys").doc("family_wallet_01").get()
  );

  // Long AES-256-GCM ciphertext strings in GiftCard succeed within bounds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("cards")
      .doc("card_e2ee_1")
      .set({
        ...validCardPayload(ALICE_UID, 2000),
        cardNumber: "enc:v1:" + "A".repeat(220),
        pinCode: "enc:v1:" + "B".repeat(120),
        secondaryBarcode: "enc:v1:" + "C".repeat(220),
        sourceUrl: "enc:v1:" + "D".repeat(700),
        notes: "enc:v1:" + "E".repeat(700),
      })
  );
});

