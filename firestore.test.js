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

function validTicketPayload(gameKey = "6_42", generatedAt = new Date(Date.now() - 1000)) {
  return {
    gameKey,
    numbersShuffled: [18, 4, 37, 9, 41, 22, 13, 34, 42, 27, 40, 31],
    numbersSorted: [4, 9, 13, 18, 22, 27, 31, 34, 37, 40, 41, 42],
    combosCount: 924,
    estimatedCostPhp: 23100,
    drawSchedule: "Tue · Thu · Sat · 9 PM PHT",
    drawsAnalyzed: 1640,
    generatedAt,
    algorithmVersion: "phase1-v1",
  };
}

function validLockPayload(gameKey = "6_42", ticketId = "ticket_1", now = new Date(Date.now() - 1000)) {
  return {
    gameKey,
    ticketId,
    lockedAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/tickets`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/locks`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/results`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/locks/6_42`).set(validLockPayload("6_42", "t1"))
  );
});

test("Cross-user access is completely blocked", async () => {
  const now = new Date(Date.now() - 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.doc(`users/${BOB_UID}/locks/6_42`).set(validLockPayload("6_42", "bob_t1", now));
    await db.doc(`users/${BOB_UID}/tickets/bob_t1`).set(validTicketPayload("6_42", now));
    await db.doc(`users/${BOB_UID}/results/bob_r1`).set({
      gameKey: "6_42",
      drawDate: "2026-12-26",
      numbers: [3, 12, 19, 25, 33, 41],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.doc(`users/${BOB_UID}/locks/6_42`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/tickets`).get());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/tickets/bob_t1`).delete());
  await assertFails(aliceDb.doc(`users/${BOB_UID}/results/bob_r1`).get());
});

test("Atomic ticket + lock batch succeeds on first generation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const batch = aliceDb.batch();
  batch.set(aliceDb.doc(`users/${ALICE_UID}/locks/6_42`), validLockPayload("6_42", "ticket_1", now));
  batch.set(aliceDb.doc(`users/${ALICE_UID}/tickets/ticket_1`), validTicketPayload("6_42", now));
  await assertSucceeds(batch.commit());
});

test("Creating ticket without atomic lock update fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tickets/orphan_t1`).set(validTicketPayload("6_42", now))
  );
});

test("24-hour lock blocks second generation before 24h and allows after 24h", async () => {
  const twentyThreeHoursAgo = new Date(Date.now() - 23 * 60 * 60 * 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/locks/6_42`).set(
      validLockPayload("6_42", "old_t1", twentyThreeHoursAgo)
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Blocked at 23h
  const blockedBatch = aliceDb.batch();
  blockedBatch.update(aliceDb.doc(`users/${ALICE_UID}/locks/6_42`), {
    ticketId: "new_t2",
    lockedAt: now,
    updatedAt: now,
  });
  blockedBatch.set(aliceDb.doc(`users/${ALICE_UID}/tickets/new_t2`), validTicketPayload("6_42", now));
  await assertFails(blockedBatch.commit());

  // Different game (6_45) is independent and succeeds
  const otherGameBatch = aliceDb.batch();
  otherGameBatch.set(aliceDb.doc(`users/${ALICE_UID}/locks/6_45`), validLockPayload("6_45", "t_645", now));
  otherGameBatch.set(aliceDb.doc(`users/${ALICE_UID}/tickets/t_645`), validTicketPayload("6_45", now));
  await assertSucceeds(otherGameBatch.commit());

  // Deleting lock document is strictly forbidden
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/locks/6_42`).delete());

  // Allowed after 24h (seed 25h ago)
  const twentyFiveHoursAgo = new Date(Date.now() - 25 * 60 * 60 * 1000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().doc(`users/${ALICE_UID}/locks/6_42`).set(
      validLockPayload("6_42", "old_t1", twentyFiveHoursAgo)
    );
  });

  const allowedBatch = aliceDb.batch();
  allowedBatch.update(aliceDb.doc(`users/${ALICE_UID}/locks/6_42`), {
    ticketId: "new_t3",
    lockedAt: now,
    updatedAt: now,
  });
  allowedBatch.set(aliceDb.doc(`users/${ALICE_UID}/tickets/new_t3`), validTicketPayload("6_42", now));
  await assertSucceeds(allowedBatch.commit());
});

test("Backdating or future-dating lockedAt fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 26 * 60 * 60 * 1000);
  const future = new Date(Date.now() + 60 * 1000);

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/locks/6_49`).set(validLockPayload("6_49", "t1", past))
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/locks/6_49`).set(validLockPayload("6_49", "t1", future))
  );
});

test("Ticket is immutable on update and owner-deletable without affecting lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);
  const batch = aliceDb.batch();
  batch.set(aliceDb.doc(`users/${ALICE_UID}/locks/6_55`), validLockPayload("6_55", "t_55", now));
  batch.set(aliceDb.doc(`users/${ALICE_UID}/tickets/t_55`), validTicketPayload("6_55", now));
  await assertSucceeds(batch.commit());

  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/tickets/t_55`).update({ combosCount: 10 })
  );
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/tickets/t_55`).delete());
  // Lock still exists and cannot be deleted
  await assertFails(aliceDb.doc(`users/${ALICE_UID}/locks/6_55`).delete());
});

test("Official results CRUD and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Valid create with optional notes omitted
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/results/res_1`).set({
      gameKey: "6_58",
      drawDate: "2026-12-25",
      numbers: [4, 11, 22, 35, 48, 57],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid partial update keeping createdAt immutable
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/results/res_1`).update({
      notes: "Verified from PCSO broadcast",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Invalid date format rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/results/res_bad`).set({
      gameKey: "6_58",
      drawDate: "12/25/2026",
      numbers: [4, 11, 22, 35, 48, 57],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Wrong number count rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/results/res_bad2`).set({
      gameKey: "6_58",
      drawDate: "2026-12-25",
      numbers: [4, 11, 22, 35, 48],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/results/res_1`).update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Extra ghost field rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/results/res_ghost`).set({
      gameKey: "6_58",
      drawDate: "2026-12-25",
      numbers: [4, 11, 22, 35, 48, 57],
      isVerified: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Empty/populated list queries on user-scoped subcollections succeed
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/results`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/tickets`).get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/locks`).get());
});
