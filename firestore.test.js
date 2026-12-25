const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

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

test("Unauthenticated user cannot read or write any player profile, history, or leaderboard", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Intruder",
      highestRoundScore: 0,
      totalScore: 0,
      completedRounds: 0,
      currentRoundNumber: 1,
      totalCorrect: 0,
      totalWrong: 0,
      bestStreak: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("question_history").get()
  );
  await assertFails(
    unauthDb.collection("leaderboard_periods").doc("all_time").collection("entries").get()
  );
});

test("Owner can create and partially update profile with XP/level/photoUrl, history, active round, and round history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(
    userRef.set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      photoUrl: "https://lh3.googleusercontent.com/a/alice",
      highestRoundScore: 0,
      totalScore: 0,
      xp: 0,
      level: 1,
      completedRounds: 0,
      currentRoundNumber: 1,
      totalCorrect: 0,
      totalWrong: 0,
      bestStreak: 0,
      bestGlobalRank: 0,
      unlockedBadgeIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    userRef.update({
      highestRoundScore: 1200,
      totalScore: 1200,
      xp: 340,
      level: 2,
      completedRounds: 1,
      currentRoundNumber: 2,
      totalCorrect: 9,
      totalWrong: 1,
      bestStreak: 6,
      bestGlobalRank: 12,
      unlockedBadgeIds: ["spark", "top_100"],
      updatedAt: updated,
    })
  );

  // Negative rank or non-string badge list must fail
  await assertFails(userRef.update({ bestGlobalRank: -1, updatedAt: updated }));
  await assertFails(userRef.update({ unlockedBadgeIds: [123], updatedAt: updated }));

  const bucketRef = userRef.collection("question_history").doc("b_0");
  await assertSucceeds(
    bucketRef.set({
      userId: ALICE_UID,
      bucketIndex: 0,
      questionIds: [1, 2, 3],
      answeredIds: [1, 2],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    bucketRef.update({
      questionIds: [1, 2, 3, 4],
      answeredIds: [1, 2, 3],
      updatedAt: updated,
    })
  );

  await assertSucceeds(userRef.collection("question_history").get());

  const activeRoundRef = userRef.collection("active_round").doc("current");
  await assertSucceeds(
    activeRoundRef.set({
      userId: ALICE_UID,
      submissionId: "sub_round_2_abc",
      roundNumber: 2,
      questionIds: [11, 12, 13, 14, 15, 16, 17, 18, 19, 20],
      currentIndex: 3,
      correctCount: 2,
      wrongCount: 1,
      roundScore: 340,
      currentStreak: 1,
      maxRoundStreak: 2,
      startedAtMs: 1766000000000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    activeRoundRef.update({
      currentIndex: 4,
      correctCount: 3,
      roundScore: 490,
      currentStreak: 2,
      maxRoundStreak: 2,
      updatedAt: updated,
    })
  );

  await assertSucceeds(activeRoundRef.delete());

  const roundHistoryRef = userRef.collection("round_history").doc("round_1");
  await assertSucceeds(
    roundHistoryRef.set({
      userId: ALICE_UID,
      roundNumber: 1,
      score: 1200,
      xpEarned: 340,
      durationMs: 42000,
      submissionId: "sub_round_1_xyz",
      correctCount: 9,
      wrongCount: 1,
      maxStreak: 6,
      difficultyLevel: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(userRef.collection("round_history").get());
});

test("Write-once round_submissions prevents duplicate awards and rejects manipulated payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const subRef = aliceDb.collection("users").doc(ALICE_UID).collection("round_submissions").doc("sub_123");

  await assertSucceeds(
    subRef.set({
      userId: ALICE_UID,
      submissionId: "sub_123",
      roundNumber: 1,
      playMode: "STANDARD",
      score: 1450,
      xpEarned: 320,
      correctCount: 9,
      wrongCount: 1,
      durationMs: 38500,
      weekKey: "weekly_2026_W51",
      monthKey: "monthly_2026_12",
      createdAt: now,
    })
  );

  // Duplicate overwrite / update or deletion MUST fail
  await assertFails(subRef.update({ score: 1500 }));
  await assertFails(subRef.delete());

  // Cheated score (> 15000) or cheated XP (> 3000) or fast (< 1000ms) MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("round_submissions").doc("sub_cheat_score").set({
      userId: ALICE_UID,
      submissionId: "sub_cheat_score",
      roundNumber: 2,
      playMode: "STANDARD",
      score: 99999,
      xpEarned: 300,
      correctCount: 10,
      wrongCount: 0,
      durationMs: 25000,
      weekKey: "weekly_2026_W51",
      monthKey: "monthly_2026_12",
      createdAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("round_submissions").doc("sub_cheat_time").set({
      userId: ALICE_UID,
      submissionId: "sub_cheat_time",
      roundNumber: 2,
      playMode: "STANDARD",
      score: 1000,
      xpEarned: 300,
      correctCount: 10,
      wrongCount: 0,
      durationMs: 100,
      weekKey: "weekly_2026_W51",
      monthKey: "monthly_2026_12",
      createdAt: now,
    })
  );
});

test("Global All-Time, Weekly, and Monthly leaderboards enforce anti-cheat rules and allow Top 100 & rank queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Alice submits scores to All-Time, Weekly, and Monthly periods
  for (const periodId of ["all_time", "weekly_2026_W51", "monthly_2026_12"]) {
    const entryRef = aliceDb.collection("leaderboard_periods").doc(periodId).collection("entries").doc(ALICE_UID);
    await assertSucceeds(
      entryRef.set({
        userId: ALICE_UID,
        periodId,
        displayName: "Alice",
        photoUrl: "https://lh3.googleusercontent.com/a/alice",
        score: 1450,
        xp: 320,
        level: 2,
        completedRounds: 1,
        bestStreak: 6,
        badgeIds: ["spark", "top_100"],
        createdAt: created,
        updatedAt: created,
      })
    );

    // Legitimate round increment update succeeds
    await assertSucceeds(
      entryRef.update({
        score: 2900,
        xp: 650,
        level: 3,
        completedRounds: 2,
        bestStreak: 8,
        badgeIds: ["spark", "top_100", "top_10"],
        updatedAt: updated,
      })
    );
  }

  // Bob can query Top 100 ordered by score DESC and higher-score count filter
  const allTimeEntries = bobDb.collection("leaderboard_periods").doc("all_time").collection("entries");
  const topSnap = await assertSucceeds(allTimeEntries.orderBy("score", "desc").limit(100).get());
  assert.equal(topSnap.docs.length, 1);
  await assertSucceeds(allTimeEntries.where("score", ">", 2000).get());

  // Identity-only update (displayName, photoUrl, badgeIds without changing score/xp/completedRounds) succeeds
  await assertSucceeds(
    aliceDb.collection("leaderboard_periods").doc("all_time").collection("entries").doc(ALICE_UID).update({
      displayName: "Alice Pro",
      photoUrl: "https://lh3.googleusercontent.com/a/alice_v2",
      badgeIds: ["spark", "top_100", "top_10", "top_3"],
      updatedAt: updated,
    })
  );

  // Invalid period name fails
  await assertFails(
    bobDb.collection("leaderboard_periods").doc("yearly_2026").collection("entries").doc(BOB_UID).set({
      userId: BOB_UID,
      periodId: "yearly_2026",
      displayName: "Bob",
      score: 100,
      xp: 50,
      level: 1,
      completedRounds: 1,
      bestStreak: 1,
      badgeIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user tampering & delete fail
  const aliceAllTimeRef = bobDb.collection("leaderboard_periods").doc("all_time").collection("entries").doc(ALICE_UID);
  await assertFails(aliceAllTimeRef.update({ score: 10000, updatedAt: updated }));
  await assertFails(aliceAllTimeRef.delete());

  // Self anti-cheat: score rollback, huge single-update jump (>15000), XP jump (>3000), or >1 round increment fail
  const aliceSelfRef = aliceDb.collection("leaderboard_periods").doc("all_time").collection("entries").doc(ALICE_UID);
  await assertFails(aliceSelfRef.update({ score: 500, updatedAt: updated }));
  await assertFails(aliceSelfRef.update({ score: 50000, updatedAt: updated }));
  await assertFails(aliceSelfRef.update({ xp: 20000, updatedAt: updated }));
  await assertFails(aliceSelfRef.update({ completedRounds: 10, updatedAt: updated }));
  await assertFails(aliceSelfRef.delete());

  // Unverified email users cannot create or update leaderboard entries across any period
  const unverifiedUid = "unverified_charlie";
  const unverifiedDb = testEnv.authenticatedContext(unverifiedUid, {
    email: "charlie@example.com",
    email_verified: false,
  }).firestore();
  for (const periodId of ["all_time", "weekly_2026_W51", "monthly_2026_12"]) {
    await assertFails(
      unverifiedDb.collection("leaderboard_periods").doc(periodId).collection("entries").doc(unverifiedUid).set({
        userId: unverifiedUid,
        periodId,
        displayName: "Charlie",
        score: 500,
        xp: 100,
        level: 1,
        completedRounds: 1,
        bestStreak: 3,
        badgeIds: [],
        createdAt: created,
        updatedAt: created,
      })
    );
  }
  const aliceUnverifiedDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    aliceUnverifiedDb.collection("leaderboard_periods").doc("all_time").collection("entries").doc(ALICE_UID).update({
      displayName: "Alice Unverified",
      updatedAt: updated,
    })
  );
});

test("Cross-user access, ghost fields, immutable createdAt/userId tampering, and future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      highestRoundScore: 100,
      totalScore: 100,
      xp: 50,
      level: 1,
      completedRounds: 1,
      currentRoundNumber: 2,
      totalCorrect: 8,
      totalWrong: 2,
      bestStreak: 4,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read or write Alice's profile or history
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("question_history").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("question_history").doc("b_0").set({
      userId: BOB_UID,
      bucketIndex: 0,
      questionIds: [1],
      answeredIds: [1],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Alice cannot inject ghost fields or mutate createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("question_history").doc("b_1").set({
      userId: ALICE_UID,
      bucketIndex: 1,
      questionIds: [501],
      answeredIds: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Daily challenge gold coin rewards enforce exact +5 increments, write-once receipts, and anti-tamper protection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t1 = new Date(Date.now() - 10000);
  const t2 = new Date(Date.now() - 5000);
  const t3 = new Date(Date.now() - 1000);

  const aliceWalletRef = aliceDb.collection("users").doc(ALICE_UID).collection("coin_wallet").doc("current");
  const claimDay1Ref = aliceDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").doc("2026-12-19");
  const claimDay2Ref = aliceDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").doc("2026-12-20");
  const claimDay3Ref = aliceDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").doc("2026-12-21");

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("coin_wallet").doc("current").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").doc("2026-12-19").get());

  // Wallet listing is always denied
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("coin_wallet").get());

  // Tampered initial balance without receipt fails
  await assertFails(
    aliceWalletRef.set({
      userId: ALICE_UID,
      balance: 500,
      lifetimeEarned: 500,
      lifetimeSpent: 0,
      createdAt: t1,
      updatedAt: t1,
    })
  );

  // Standalone claim receipt without updating wallet fails
  await assertFails(
    claimDay1Ref.set({
      userId: ALICE_UID,
      dateIso: "2026-12-19",
      coinsAwarded: 5,
      claimedAt: t1,
    })
  );

  // Atomic first daily challenge reward (+5 + write-once claim receipt) succeeds
  const firstClaimBatch = aliceDb.batch();
  firstClaimBatch.set(claimDay1Ref, {
    userId: ALICE_UID,
    dateIso: "2026-12-19",
    coinsAwarded: 5,
    claimedAt: t1,
  });
  firstClaimBatch.set(aliceWalletRef, {
    userId: ALICE_UID,
    balance: 5,
    lifetimeEarned: 5,
    lifetimeSpent: 0,
    lastClaimDate: "2026-12-19",
    createdAt: t1,
    updatedAt: t1,
  });
  await assertSucceeds(firstClaimBatch.commit());

  // Duplicate same-day claim MUST fail
  const duplicateBatch = aliceDb.batch();
  duplicateBatch.set(claimDay1Ref, {
    userId: ALICE_UID,
    dateIso: "2026-12-19",
    coinsAwarded: 5,
    claimedAt: t2,
  });
  duplicateBatch.update(aliceWalletRef, {
    balance: 10,
    lifetimeEarned: 10,
    lastClaimDate: "2026-12-19",
    updatedAt: t2,
  });
  await assertFails(duplicateBatch.commit());

  // Reusing same-day receipt cannot update wallet again
  await assertFails(
    aliceWalletRef.update({
      balance: 10,
      lifetimeEarned: 10,
      lastClaimDate: "2026-12-19",
      updatedAt: t2,
    })
  );

  // Updating wallet without a new receipt MUST fail
  await assertFails(
    aliceWalletRef.update({
      balance: 10,
      lifetimeEarned: 10,
      lastClaimDate: "2026-12-20",
      updatedAt: t2,
    })
  );

  // Tampering with reward amount (+10 instead of +5) MUST fail even with a receipt
  const cheatAmountBatch = aliceDb.batch();
  cheatAmountBatch.set(claimDay2Ref, {
    userId: ALICE_UID,
    dateIso: "2026-12-20",
    coinsAwarded: 10,
    claimedAt: t2,
  });
  cheatAmountBatch.update(aliceWalletRef, {
    balance: 15,
    lifetimeEarned: 15,
    lastClaimDate: "2026-12-20",
    updatedAt: t2,
  });
  await assertFails(cheatAmountBatch.commit());

  // Legitimate next-day claim (+5 -> total 10) succeeds
  const secondClaimBatch = aliceDb.batch();
  secondClaimBatch.set(claimDay2Ref, {
    userId: ALICE_UID,
    dateIso: "2026-12-20",
    coinsAwarded: 5,
    claimedAt: t2,
  });
  secondClaimBatch.update(aliceWalletRef, {
    balance: 10,
    lifetimeEarned: 10,
    lastClaimDate: "2026-12-20",
    updatedAt: t2,
  });
  await assertSucceeds(secondClaimBatch.commit());

  // Even with a valid 5-coin receipt, bumping wallet by +10 fails
  const mismatchBatch = aliceDb.batch();
  mismatchBatch.set(claimDay3Ref, {
    userId: ALICE_UID,
    dateIso: "2026-12-21",
    coinsAwarded: 5,
    claimedAt: t3,
  });
  mismatchBatch.update(aliceWalletRef, {
    balance: 20,
    lifetimeEarned: 20,
    lastClaimDate: "2026-12-21",
    updatedAt: t3,
  });
  await assertFails(mismatchBatch.commit());

  // Receipt and wallet updates/deletes are blocked
  await assertFails(claimDay1Ref.update({ coinsAwarded: 50 }));
  await assertFails(claimDay1Ref.delete());
  await assertFails(aliceWalletRef.delete());

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceWalletRef.update({
      isAdmin: true,
      updatedAt: t3,
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("coin_wallet").doc("current").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").doc("2026-12-19").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("coin_wallet").doc("current").update({
      balance: 999,
      lifetimeEarned: 999,
      updatedAt: t3,
    })
  );

  // Owner can read their own wallet and claim history
  const walletSnap = await assertSucceeds(aliceWalletRef.get());
  assert.equal(walletSnap.data().balance, 10);
  const claimsSnap = await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").get()
  );
  assert.equal(claimsSnap.docs.length, 2);
});

test("Normal round gold coin rewards enforce exact +2 increments, write-once receipts, and coexist safely with daily +5 rewards", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t1 = new Date(Date.now() - 15000);
  const t2 = new Date(Date.now() - 10000);
  const t3 = new Date(Date.now() - 5000);
  const t4 = new Date(Date.now() - 1000);

  const walletRef = aliceDb.collection("users").doc(ALICE_UID).collection("coin_wallet").doc("current");
  const round1Ref = aliceDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").doc("round_1");
  const round2Ref = aliceDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").doc("round_2");
  const round3Ref = aliceDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").doc("round_3");
  const daily1Ref = aliceDb.collection("users").doc(ALICE_UID).collection("daily_coin_claims").doc("2026-12-20");

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").doc("round_1").get());

  // Standalone round claim receipt without wallet update fails
  await assertFails(
    round1Ref.set({
      userId: ALICE_UID,
      claimId: "round_1",
      roundNumber: 1,
      submissionId: "sub_r1",
      coinsAwarded: 2,
      claimedAt: t1,
    })
  );

  // Atomic first normal round reward (+2 + write-once round_1 receipt) succeeds
  const r1Batch = aliceDb.batch();
  r1Batch.set(round1Ref, {
    userId: ALICE_UID,
    claimId: "round_1",
    roundNumber: 1,
    submissionId: "sub_r1",
    coinsAwarded: 2,
    claimedAt: t1,
  });
  r1Batch.set(walletRef, {
    userId: ALICE_UID,
    balance: 2,
    lifetimeEarned: 2,
    lifetimeSpent: 0,
    lastClaimRef: "round_1",
    createdAt: t1,
    updatedAt: t1,
  });
  await assertSucceeds(r1Batch.commit());

  // Duplicate round_1 claim even with a new submissionId MUST fail
  const dupR1Batch = aliceDb.batch();
  dupR1Batch.set(round1Ref, {
    userId: ALICE_UID,
    claimId: "round_1",
    roundNumber: 1,
    submissionId: "sub_r1_replay",
    coinsAwarded: 2,
    claimedAt: t2,
  });
  dupR1Batch.update(walletRef, {
    balance: 4,
    lifetimeEarned: 4,
    lastClaimRef: "round_1",
    updatedAt: t2,
  });
  await assertFails(dupR1Batch.commit());

  // Tampered amount (+5 instead of +2) on a normal round MUST fail
  const cheatR2Batch = aliceDb.batch();
  cheatR2Batch.set(round2Ref, {
    userId: ALICE_UID,
    claimId: "round_2",
    roundNumber: 2,
    submissionId: "sub_r2",
    coinsAwarded: 5,
    claimedAt: t2,
  });
  cheatR2Batch.update(walletRef, {
    balance: 7,
    lifetimeEarned: 7,
    lastClaimRef: "round_2",
    updatedAt: t2,
  });
  await assertFails(cheatR2Batch.commit());

  // Even with valid 2-coin receipt, bumping wallet by +10 MUST fail
  const mismatchR2Batch = aliceDb.batch();
  mismatchR2Batch.set(round2Ref, {
    userId: ALICE_UID,
    claimId: "round_2",
    roundNumber: 2,
    submissionId: "sub_r2",
    coinsAwarded: 2,
    claimedAt: t2,
  });
  mismatchR2Batch.update(walletRef, {
    balance: 12,
    lifetimeEarned: 12,
    lastClaimRef: "round_2",
    updatedAt: t2,
  });
  await assertFails(mismatchR2Batch.commit());

  // Coexistence: Daily Challenge (+5) on top of normal round (+2) -> total 7 succeeds!
  const dailyBatch = aliceDb.batch();
  dailyBatch.set(daily1Ref, {
    userId: ALICE_UID,
    dateIso: "2026-12-20",
    coinsAwarded: 5,
    claimedAt: t2,
  });
  dailyBatch.update(walletRef, {
    balance: 7,
    lifetimeEarned: 7,
    lastClaimDate: "2026-12-20",
    updatedAt: t2,
  });
  await assertSucceeds(dailyBatch.commit());

  // Second normal round (+2) on top of daily (+5) -> total 9 succeeds!
  const r2Batch = aliceDb.batch();
  r2Batch.set(round2Ref, {
    userId: ALICE_UID,
    claimId: "round_2",
    roundNumber: 2,
    submissionId: "sub_r2",
    coinsAwarded: 2,
    claimedAt: t3,
  });
  r2Batch.update(walletRef, {
    balance: 9,
    lifetimeEarned: 9,
    lastClaimRef: "round_2",
    updatedAt: t3,
  });
  await assertSucceeds(r2Batch.commit());

  // Trying to combine daily (+5) and normal round (+2) into a single +7 update MUST fail
  const combinedCheatBatch = aliceDb.batch();
  combinedCheatBatch.set(round3Ref, {
    userId: ALICE_UID,
    claimId: "round_3",
    roundNumber: 3,
    submissionId: "sub_r3",
    coinsAwarded: 2,
    claimedAt: t4,
  });
  combinedCheatBatch.update(walletRef, {
    balance: 16,
    lifetimeEarned: 16,
    lastClaimRef: "round_3",
    lastClaimDate: "2026-12-21",
    updatedAt: t4,
  });
  await assertFails(combinedCheatBatch.commit());

  // Invalid claimId format / mismatched roundNumber rejected
  const badIdRef = aliceDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").doc("round_3");
  const badMismatchBatch = aliceDb.batch();
  badMismatchBatch.set(badIdRef, {
    userId: ALICE_UID,
    claimId: "round_3",
    roundNumber: 99,
    submissionId: "sub_r99",
    coinsAwarded: 2,
    claimedAt: t4,
  });
  badMismatchBatch.update(walletRef, {
    balance: 11,
    lifetimeEarned: 11,
    lastClaimRef: "round_3",
    updatedAt: t4,
  });
  await assertFails(badMismatchBatch.commit());

  // Updates/deletes and cross-user reads/writes blocked
  await assertFails(round1Ref.update({ coinsAwarded: 20 }));
  await assertFails(round1Ref.delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").doc("round_1").get());

  // Final balance is strictly 9 (round_1=2 + daily_1=5 + round_2=2)
  const finalWallet = await assertSucceeds(walletRef.get());
  assert.equal(finalWallet.data().balance, 9);
  const roundClaims = await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("round_coin_claims").get()
  );
  assert.equal(roundClaims.docs.length, 2);
});

test("Daily login streak enforces 1-2-3-4-5-6-15 schedule, resets, write-once receipts, and anti-cheat separation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = new Date(Date.now() - 5000);

  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const walletRef = userRef.collection("coin_wallet").doc("current");
  const streakRef = userRef.collection("login_streak").doc("current");
  const streakClaimRef = (d) => userRef.collection("streak_coin_claims").doc(d);

  // Unauthenticated and cross-user denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("login_streak").doc("current").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("streak_coin_claims").doc("2026-12-01").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("login_streak").doc("current").get());

  // Listing login_streak collection denied
  await assertFails(userRef.collection("login_streak").get());

  // Skipping straight to Day 7 (+15) on first claim MUST fail
  const skipBatch = aliceDb.batch();
  skipBatch.set(streakClaimRef("2026-12-01"), {
    userId: ALICE_UID,
    dateIso: "2026-12-01",
    streakDay: 7,
    coinsAwarded: 15,
    claimedAt: t,
  });
  skipBatch.set(streakRef, {
    userId: ALICE_UID,
    currentStreak: 7,
    longestStreak: 7,
    lastClaimDate: "2026-12-01",
    lastClaimDay: 7,
    createdAt: t,
    updatedAt: t,
  });
  skipBatch.set(walletRef, {
    userId: ALICE_UID,
    balance: 15,
    lifetimeEarned: 15,
    lifetimeSpent: 0,
    lastStreakClaimDate: "2026-12-01",
    createdAt: t,
    updatedAt: t,
  });
  await assertFails(skipBatch.commit());

  // Wrong coin amount on Day 1 (+5 instead of +1) MUST fail
  const wrongCoinBatch = aliceDb.batch();
  wrongCoinBatch.set(streakClaimRef("2026-12-01"), {
    userId: ALICE_UID,
    dateIso: "2026-12-01",
    streakDay: 1,
    coinsAwarded: 5,
    claimedAt: t,
  });
  wrongCoinBatch.set(streakRef, {
    userId: ALICE_UID,
    currentStreak: 1,
    longestStreak: 1,
    lastClaimDate: "2026-12-01",
    lastClaimDay: 1,
    createdAt: t,
    updatedAt: t,
  });
  wrongCoinBatch.set(walletRef, {
    userId: ALICE_UID,
    balance: 5,
    lifetimeEarned: 5,
    lifetimeSpent: 0,
    lastStreakClaimDate: "2026-12-01",
    createdAt: t,
    updatedAt: t,
  });
  await assertFails(wrongCoinBatch.commit());

  // Standalone streak claim receipt without wallet update MUST fail
  await assertFails(
    streakClaimRef("2026-12-01").set({
      userId: ALICE_UID,
      dateIso: "2026-12-01",
      streakDay: 1,
      coinsAwarded: 1,
      claimedAt: t,
    })
  );

  // Full 7-day progression: 1 + 2 + 3 + 4 + 5 + 6 + 15 = 36 coins
  const schedule = [
    { date: "2026-12-01", streak: 1, day: 1, coins: 1, total: 1 },
    { date: "2026-12-02", streak: 2, day: 2, coins: 2, total: 3 },
    { date: "2026-12-03", streak: 3, day: 3, coins: 3, total: 6 },
    { date: "2026-12-04", streak: 4, day: 4, coins: 4, total: 10 },
    { date: "2026-12-05", streak: 5, day: 5, coins: 5, total: 15 },
    { date: "2026-12-06", streak: 6, day: 6, coins: 6, total: 21 },
    { date: "2026-12-07", streak: 7, day: 7, coins: 15, total: 36 },
  ];

  for (const step of schedule) {
    const batch = aliceDb.batch();
    batch.set(streakClaimRef(step.date), {
      userId: ALICE_UID,
      dateIso: step.date,
      streakDay: step.day,
      coinsAwarded: step.coins,
      claimedAt: t,
    });
    if (step.streak === 1) {
      batch.set(streakRef, {
        userId: ALICE_UID,
        currentStreak: step.streak,
        longestStreak: step.streak,
        lastClaimDate: step.date,
        lastClaimDay: step.day,
        createdAt: t,
        updatedAt: t,
      });
      batch.set(walletRef, {
        userId: ALICE_UID,
        balance: step.total,
        lifetimeEarned: step.total,
        lifetimeSpent: 0,
        lastStreakClaimDate: step.date,
        createdAt: t,
        updatedAt: t,
      });
    } else {
      batch.update(streakRef, {
        currentStreak: step.streak,
        longestStreak: step.streak,
        lastClaimDate: step.date,
        lastClaimDay: step.day,
        updatedAt: t,
      });
      batch.update(walletRef, {
        balance: step.total,
        lifetimeEarned: step.total,
        lastStreakClaimDate: step.date,
        updatedAt: t,
      });
    }
    await assertSucceeds(batch.commit());
  }

  // Duplicate claim on Day 7 MUST fail
  const dupBatch = aliceDb.batch();
  dupBatch.set(streakClaimRef("2026-12-07"), {
    userId: ALICE_UID,
    dateIso: "2026-12-07",
    streakDay: 7,
    coinsAwarded: 15,
    claimedAt: t,
  });
  dupBatch.update(streakRef, {
    currentStreak: 7,
    longestStreak: 7,
    lastClaimDate: "2026-12-07",
    lastClaimDay: 7,
    updatedAt: t,
  });
  dupBatch.update(walletRef, {
    balance: 51,
    lifetimeEarned: 51,
    lastStreakClaimDate: "2026-12-07",
    updatedAt: t,
  });
  await assertFails(dupBatch.commit());

  // Tampering or deleting claim receipt or streak doc MUST fail
  await assertFails(streakClaimRef("2026-12-07").update({ coinsAwarded: 50 }));
  await assertFails(streakClaimRef("2026-12-07").delete());
  await assertFails(streakRef.delete());

  // Missed day resets streak to 1 (+1 coin) while keeping longestStreak = 7
  const resetBatch = aliceDb.batch();
  resetBatch.set(streakClaimRef("2026-12-10"), {
    userId: ALICE_UID,
    dateIso: "2026-12-10",
    streakDay: 1,
    coinsAwarded: 1,
    claimedAt: t,
  });
  resetBatch.update(streakRef, {
    currentStreak: 1,
    longestStreak: 7,
    lastClaimDate: "2026-12-10",
    lastClaimDay: 1,
    updatedAt: t,
  });
  resetBatch.update(walletRef, {
    balance: 37,
    lifetimeEarned: 37,
    lastStreakClaimDate: "2026-12-10",
    updatedAt: t,
  });
  await assertSucceeds(resetBatch.commit());

  // Coexistence: Daily Challenge (+5) and Normal Round (+2) still work cleanly on top of streak (37 + 5 + 2 = 44)
  const dailyBatch = aliceDb.batch();
  dailyBatch.set(userRef.collection("daily_coin_claims").doc("2026-12-10"), {
    userId: ALICE_UID,
    dateIso: "2026-12-10",
    coinsAwarded: 5,
    claimedAt: t,
  });
  dailyBatch.update(walletRef, {
    balance: 42,
    lifetimeEarned: 42,
    lastClaimDate: "2026-12-10",
    updatedAt: t,
  });
  await assertSucceeds(dailyBatch.commit());

  const roundBatch = aliceDb.batch();
  roundBatch.set(userRef.collection("round_coin_claims").doc("round_1"), {
    userId: ALICE_UID,
    claimId: "round_1",
    roundNumber: 1,
    submissionId: "sub_round_1",
    coinsAwarded: 2,
    claimedAt: t,
  });
  roundBatch.update(walletRef, {
    balance: 44,
    lifetimeEarned: 44,
    lastClaimRef: "round_1",
    updatedAt: t,
  });
  await assertSucceeds(roundBatch.commit());

  // Mixing streak + daily challenge in a single wallet write MUST fail
  const mixBatch = aliceDb.batch();
  mixBatch.set(streakClaimRef("2026-12-11"), {
    userId: ALICE_UID,
    dateIso: "2026-12-11",
    streakDay: 2,
    coinsAwarded: 2,
    claimedAt: t,
  });
  mixBatch.update(streakRef, {
    currentStreak: 2,
    longestStreak: 7,
    lastClaimDate: "2026-12-11",
    lastClaimDay: 2,
    updatedAt: t,
  });
  mixBatch.update(walletRef, {
    balance: 51,
    lifetimeEarned: 51,
    lastStreakClaimDate: "2026-12-11",
    lastClaimDate: "2026-12-11",
    updatedAt: t,
  });
  await assertFails(mixBatch.commit());

  const walletSnap = await assertSucceeds(walletRef.get());
  assert.equal(walletSnap.data().balance, 44);
  const streakSnap = await assertSucceeds(streakRef.get());
  assert.equal(streakSnap.data().currentStreak, 1);
  assert.equal(streakSnap.data().longestStreak, 7);
});

test("Gold Coin Shop enforces exact prices, write-once receipts, owned-only equip, and anti-tamper rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t = new Date(Date.now() - 2000);

  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  const walletRef = userRef.collection("coin_wallet").doc("current");
  const inventoryRef = userRef.collection("shop_inventory").doc("current");
  const purchaseRef = (id) => userRef.collection("shop_purchases").doc(id);

  // Seed Alice's profile (1,999 correct answers — just below 2,000!) and wallet (15,000 coins)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      highestRoundScore: 0,
      totalScore: 0,
      completedRounds: 200,
      currentRoundNumber: 201,
      totalCorrect: 1999,
      totalWrong: 50,
      bestStreak: 10,
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("coin_wallet")
      .doc("current")
      .set({
        userId: ALICE_UID,
        balance: 15000,
        lifetimeEarned: 15000,
        lifetimeSpent: 0,
        createdAt: new Date(Date.now() - 10000),
        updatedAt: new Date(Date.now() - 10000),
      });
  });

  // Unauthenticated and cross-user reads/writes denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("shop_inventory").doc("current").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_inventory").doc("current").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("shop_purchases").doc("buy_bob").get());

  // 1. Valid helper purchases: hint (10) and remove_two (20) -> spent 30, balance 14,970
  const b1 = aliceDb.batch();
  b1.set(purchaseRef("buy_hint_1"), {
    userId: ALICE_UID,
    purchaseId: "buy_hint_1",
    itemId: "consumable_hint",
    pricePaid: 10,
    quantity: 1,
    purchasedAt: t,
  });
  b1.update(walletRef, {
    balance: 14990,
    lifetimeSpent: 10,
    lastPurchaseId: "buy_hint_1",
    updatedAt: t,
  });
  b1.set(inventoryRef, {
    userId: ALICE_UID,
    hintCount: 1,
    removeTwoCount: 0,
    extraTimeCount: 0,
    ownedItemIds: [],
    equippedAvatarId: null,
    equippedFrameId: null,
    equippedTitleId: null,
    createdAt: t,
    updatedAt: t,
  });
  await assertSucceeds(b1.commit());

  const b1b = aliceDb.batch();
  b1b.set(purchaseRef("buy_remove2_1"), {
    userId: ALICE_UID,
    purchaseId: "buy_remove2_1",
    itemId: "consumable_remove_two",
    pricePaid: 20,
    quantity: 1,
    purchasedAt: t,
  });
  b1b.update(walletRef, {
    balance: 14970,
    lifetimeSpent: 30,
    lastPurchaseId: "buy_remove2_1",
    updatedAt: t,
  });
  b1b.update(inventoryRef, {
    removeTwoCount: 1,
    updatedAt: t,
  });
  await assertSucceeds(b1b.commit());

  // 2. Valid open cosmetics: avatar_phoenix (1,250), frame_silver_aurora (800), title_puzzle_master (300)
  const b2 = aliceDb.batch();
  b2.set(purchaseRef("buy_avatar_1"), {
    userId: ALICE_UID,
    purchaseId: "buy_avatar_1",
    itemId: "avatar_phoenix",
    pricePaid: 1250,
    quantity: 1,
    purchasedAt: t,
  });
  b2.update(walletRef, {
    balance: 13720,
    lifetimeSpent: 1280,
    lastPurchaseId: "buy_avatar_1",
    updatedAt: t,
  });
  b2.update(inventoryRef, {
    ownedItemIds: ["avatar_phoenix"],
    equippedAvatarId: "avatar_phoenix",
    updatedAt: t,
  });
  await assertSucceeds(b2.commit());

  const b3 = aliceDb.batch();
  b3.set(purchaseRef("buy_frame_1"), {
    userId: ALICE_UID,
    purchaseId: "buy_frame_1",
    itemId: "frame_silver_aurora",
    pricePaid: 800,
    quantity: 1,
    purchasedAt: t,
  });
  b3.update(walletRef, {
    balance: 12920,
    lifetimeSpent: 2080,
    lastPurchaseId: "buy_frame_1",
    updatedAt: t,
  });
  b3.update(inventoryRef, {
    ownedItemIds: ["avatar_phoenix", "frame_silver_aurora"],
    equippedFrameId: "frame_silver_aurora",
    updatedAt: t,
  });
  await assertSucceeds(b3.commit());

  const b4 = aliceDb.batch();
  b4.set(purchaseRef("buy_title_1"), {
    userId: ALICE_UID,
    purchaseId: "buy_title_1",
    itemId: "title_puzzle_master",
    pricePaid: 300,
    quantity: 1,
    purchasedAt: t,
  });
  b4.update(walletRef, {
    balance: 12620,
    lifetimeSpent: 2380,
    lastPurchaseId: "buy_title_1",
    updatedAt: t,
  });
  b4.update(inventoryRef, {
    ownedItemIds: ["avatar_phoenix", "frame_silver_aurora", "title_puzzle_master"],
    equippedTitleId: "title_puzzle_master",
    updatedAt: t,
  });
  await assertSucceeds(b4.commit());

  // 3. ALLOW frame_imperial_gold (1,900, req 1,000) because totalCorrect = 1,999 >= 1,000
  const bFrame3 = aliceDb.batch();
  bFrame3.set(purchaseRef("buy_frame_3"), {
    userId: ALICE_UID,
    purchaseId: "buy_frame_3",
    itemId: "frame_imperial_gold",
    pricePaid: 1900,
    quantity: 1,
    purchasedAt: t,
  });
  bFrame3.update(walletRef, {
    balance: 10720,
    lifetimeSpent: 4280,
    lastPurchaseId: "buy_frame_3",
    updatedAt: t,
  });
  bFrame3.update(inventoryRef, {
    ownedItemIds: ["avatar_phoenix", "frame_silver_aurora", "title_puzzle_master", "frame_imperial_gold"],
    updatedAt: t,
  });
  await assertSucceeds(bFrame3.commit());

  // 4. DENY locked items at totalCorrect = 1,999 (avatar_royal_owl requires 2,000; title_golden_oracle requires 2,000)
  const lockedAvatar = aliceDb.batch();
  lockedAvatar.set(purchaseRef("buy_locked_owl"), {
    userId: ALICE_UID,
    purchaseId: "buy_locked_owl",
    itemId: "avatar_royal_owl",
    pricePaid: 5000,
    quantity: 1,
    purchasedAt: t,
  });
  lockedAvatar.update(walletRef, {
    balance: 5720,
    lifetimeSpent: 9280,
    lastPurchaseId: "buy_locked_owl",
    updatedAt: t,
  });
  await assertFails(lockedAvatar.commit());

  const lockedTitle = aliceDb.batch();
  lockedTitle.set(purchaseRef("buy_locked_oracle"), {
    userId: ALICE_UID,
    purchaseId: "buy_locked_oracle",
    itemId: "title_golden_oracle",
    pricePaid: 3500,
    quantity: 1,
    purchasedAt: t,
  });
  lockedTitle.update(walletRef, {
    balance: 7220,
    lifetimeSpent: 7780,
    lastPurchaseId: "buy_locked_oracle",
    updatedAt: t,
  });
  await assertFails(lockedTitle.commit());

  // 5. Raise totalCorrect to 2,000 -> avatar_royal_owl unlocks, STILL deducts full 5,000 coins!
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).update({ totalCorrect: 2000 });
  });
  const unlockedAvatar = aliceDb.batch();
  unlockedAvatar.set(purchaseRef("buy_unlocked_owl"), {
    userId: ALICE_UID,
    purchaseId: "buy_unlocked_owl",
    itemId: "avatar_royal_owl",
    pricePaid: 5000,
    quantity: 1,
    purchasedAt: t,
  });
  unlockedAvatar.update(walletRef, {
    balance: 5720,
    lifetimeSpent: 9280,
    lastPurchaseId: "buy_unlocked_owl",
    updatedAt: t,
  });
  unlockedAvatar.update(inventoryRef, {
    ownedItemIds: [
      "avatar_phoenix",
      "frame_silver_aurora",
      "title_puzzle_master",
      "frame_imperial_gold",
      "avatar_royal_owl",
    ],
    updatedAt: t,
  });
  await assertSucceeds(unlockedAvatar.commit());

  // 6. DENY old/tampered price (5 coins for 10-coin hint) and removed items (bundle/extra_time)
  const oldPriceHint = aliceDb.batch();
  oldPriceHint.set(purchaseRef("buy_old_hint"), {
    userId: ALICE_UID,
    purchaseId: "buy_old_hint",
    itemId: "consumable_hint",
    pricePaid: 5,
    quantity: 1,
    purchasedAt: t,
  });
  oldPriceHint.update(walletRef, {
    balance: 5715,
    lifetimeSpent: 9285,
    lastPurchaseId: "buy_old_hint",
    updatedAt: t,
  });
  await assertFails(oldPriceHint.commit());

  const removedItem = aliceDb.batch();
  removedItem.set(purchaseRef("buy_removed_bundle"), {
    userId: ALICE_UID,
    purchaseId: "buy_removed_bundle",
    itemId: "consumable_hint_bundle",
    pricePaid: 12,
    quantity: 3,
    purchasedAt: t,
  });
  removedItem.update(walletRef, {
    balance: 5708,
    lifetimeSpent: 9292,
    lastPurchaseId: "buy_removed_bundle",
    updatedAt: t,
  });
  await assertFails(removedItem.commit());

  // 7. DENY locked frame_obsidian_crown (requires 2,500) at totalCorrect = 2,000
  const lockedFrame4 = aliceDb.batch();
  lockedFrame4.set(purchaseRef("buy_locked_f4"), {
    userId: ALICE_UID,
    purchaseId: "buy_locked_f4",
    itemId: "frame_obsidian_crown",
    pricePaid: 2500,
    quantity: 1,
    purchasedAt: t,
  });
  lockedFrame4.update(walletRef, {
    balance: 3220,
    lifetimeSpent: 11780,
    lastPurchaseId: "buy_locked_f4",
    updatedAt: t,
  });
  await assertFails(lockedFrame4.commit());

  // 8. DENY modifying or deleting a write-once purchase receipt
  await assertFails(purchaseRef("buy_hint_1").update({ pricePaid: 1 }));
  await assertFails(purchaseRef("buy_hint_1").delete());

  // 9. DENY equipping an unowned cosmetic
  await assertFails(
    inventoryRef.update({
      equippedFrameId: "frame_obsidian_crown",
      updatedAt: t,
    })
  );

  // 10. ALLOW unequipping an owned cosmetic and decrementing consumable stock when used
  await assertSucceeds(
    inventoryRef.update({
      equippedTitleId: null,
      hintCount: 0,
      updatedAt: t,
    })
  );

  // 11. DENY shrinking ownedItemIds
  await assertFails(
    inventoryRef.update({
      ownedItemIds: ["avatar_phoenix"],
      updatedAt: t,
    })
  );

  // 12. DENY mixing spend + reward in a single wallet write
  const mixSpendReward = aliceDb.batch();
  mixSpendReward.set(purchaseRef("buy_mix_1"), {
    userId: ALICE_UID,
    purchaseId: "buy_mix_1",
    itemId: "consumable_hint",
    pricePaid: 10,
    quantity: 1,
    purchasedAt: t,
  });
  mixSpendReward.update(walletRef, {
    balance: 5715,
    lifetimeEarned: 15005,
    lifetimeSpent: 9290,
    lastPurchaseId: "buy_mix_1",
    lastClaimDate: "2026-12-20",
    updatedAt: t,
  });
  await assertFails(mixSpendReward.commit());

  // Final wallet integrity: 5,720 remaining, 15,000 earned untouched, 9,280 spent
  const finalWallet = await assertSucceeds(walletRef.get());
  assert.equal(finalWallet.data().balance, 5720);
  assert.equal(finalWallet.data().lifetimeEarned, 15000);
  assert.equal(finalWallet.data().lifetimeSpent, 9280);
});

test("banners category enforces exact prices, 2,000/4,500 unlocks, and equippedBannerId ownership", async () => {
  const BANNER_USER = "alice_banners_uid";
  const aliceDb = testEnv.authenticatedContext(BANNER_USER, { email: "banners@example.com" }).firestore();
  const userRef = aliceDb.collection("users").doc(BANNER_USER);
  const walletRef = userRef.collection("coin_wallet").doc("current");
  const inventoryRef = userRef.collection("shop_inventory").doc("current");
  const purchaseRef = (id) => userRef.collection("shop_purchases").doc(id);
  const t = new Date(Date.now() - 2000);

  // Seed user at totalCorrect = 1,999 and wallet = 10,000 coins via admin rules-bypass
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(BANNER_USER).set({
      userId: BANNER_USER,
      displayName: "Banner Player",
      highestRoundScore: 1000,
      totalScore: 50000,
      completedRounds: 200,
      currentRoundNumber: 201,
      totalCorrect: 1999,
      totalWrong: 50,
      bestStreak: 10,
      createdAt: t,
      updatedAt: t,
    });
    await adminDb.collection("users").doc(BANNER_USER).collection("coin_wallet").doc("current").set({
      userId: BANNER_USER,
      balance: 10000,
      lifetimeEarned: 10000,
      lifetimeSpent: 0,
      createdAt: t,
      updatedAt: t,
    });
  });

  // 1. ALLOW immediate purchase of Elite Banner (500 coins) and Hero Banner (1,100 coins)
  const buyElite = aliceDb.batch();
  buyElite.set(purchaseRef("buy_banner_elite"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_elite",
    itemId: "banner_elite",
    pricePaid: 500,
    quantity: 1,
    purchasedAt: t,
  });
  buyElite.update(walletRef, {
    balance: 9500,
    lifetimeSpent: 500,
    lastPurchaseId: "buy_banner_elite",
    updatedAt: t,
  });
  buyElite.set(inventoryRef, {
    userId: BANNER_USER,
    hintCount: 0,
    removeTwoCount: 0,
    extraTimeCount: 0,
    ownedItemIds: ["banner_elite"],
    equippedAvatarId: null,
    equippedFrameId: null,
    equippedTitleId: null,
    equippedBannerId: "banner_elite",
    createdAt: t,
    updatedAt: t,
  });
  await assertSucceeds(buyElite.commit());

  // 2. DENY wrong price for Hero Banner (1,000 instead of 1,100)
  const badHeroPrice = aliceDb.batch();
  badHeroPrice.set(purchaseRef("buy_banner_hero_bad"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_hero_bad",
    itemId: "banner_hero",
    pricePaid: 1000,
    quantity: 1,
    purchasedAt: t,
  });
  badHeroPrice.update(walletRef, {
    balance: 8500,
    lifetimeSpent: 1500,
    lastPurchaseId: "buy_banner_hero_bad",
    updatedAt: t,
  });
  await assertFails(badHeroPrice.commit());

  // 3. ALLOW Hero Banner at exact 1,100 coins
  const buyHero = aliceDb.batch();
  buyHero.set(purchaseRef("buy_banner_hero"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_hero",
    itemId: "banner_hero",
    pricePaid: 1100,
    quantity: 1,
    purchasedAt: t,
  });
  buyHero.update(walletRef, {
    balance: 8400,
    lifetimeSpent: 1600,
    lastPurchaseId: "buy_banner_hero",
    updatedAt: t,
  });
  buyHero.update(inventoryRef, {
    ownedItemIds: ["banner_elite", "banner_hero"],
    equippedBannerId: "banner_hero",
    updatedAt: t,
  });
  await assertSucceeds(buyHero.commit());

  // 4. DENY equipping unowned Genius Banner
  await assertFails(
    inventoryRef.update({
      equippedBannerId: "banner_genius",
      updatedAt: t,
    })
  );

  // 5. DENY locked Genius Banner (requires 2,000) at totalCorrect = 1,999
  const lockedGenius = aliceDb.batch();
  lockedGenius.set(purchaseRef("buy_banner_genius_locked"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_genius_locked",
    itemId: "banner_genius",
    pricePaid: 1600,
    quantity: 1,
    purchasedAt: t,
  });
  lockedGenius.update(walletRef, {
    balance: 6800,
    lifetimeSpent: 3200,
    lastPurchaseId: "buy_banner_genius_locked",
    updatedAt: t,
  });
  await assertFails(lockedGenius.commit());

  // 6. Raise totalCorrect to 2,000 -> Genius unlocks, MUST still pay full 1,600 coins!
  await assertSucceeds(userRef.update({ totalCorrect: 2000, updatedAt: t }));

  const buyGenius = aliceDb.batch();
  buyGenius.set(purchaseRef("buy_banner_genius"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_genius",
    itemId: "banner_genius",
    pricePaid: 1600,
    quantity: 1,
    purchasedAt: t,
  });
  buyGenius.update(walletRef, {
    balance: 6800,
    lifetimeSpent: 3200,
    lastPurchaseId: "buy_banner_genius",
    updatedAt: t,
  });
  buyGenius.update(inventoryRef, {
    ownedItemIds: ["banner_elite", "banner_genius", "banner_hero"],
    equippedBannerId: "banner_genius",
    updatedAt: t,
  });
  await assertSucceeds(buyGenius.commit());

  // 7. DENY locked Legend Banner (requires 4,500) at totalCorrect = 4,499
  await assertSucceeds(userRef.update({ totalCorrect: 4499, updatedAt: t }));
  const lockedLegend = aliceDb.batch();
  lockedLegend.set(purchaseRef("buy_banner_legend_locked"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_legend_locked",
    itemId: "banner_legend",
    pricePaid: 2200,
    quantity: 1,
    purchasedAt: t,
  });
  lockedLegend.update(walletRef, {
    balance: 4600,
    lifetimeSpent: 5400,
    lastPurchaseId: "buy_banner_legend_locked",
    updatedAt: t,
  });
  await assertFails(lockedLegend.commit());

  // 8. Raise totalCorrect to 4,500 -> Legend unlocks, STILL deducts full 2,200 coins!
  await assertSucceeds(userRef.update({ totalCorrect: 4500, updatedAt: t }));
  const buyLegend = aliceDb.batch();
  buyLegend.set(purchaseRef("buy_banner_legend"), {
    userId: BANNER_USER,
    purchaseId: "buy_banner_legend",
    itemId: "banner_legend",
    pricePaid: 2200,
    quantity: 1,
    purchasedAt: t,
  });
  buyLegend.update(walletRef, {
    balance: 4600,
    lifetimeSpent: 5400,
    lastPurchaseId: "buy_banner_legend",
    updatedAt: t,
  });
  buyLegend.update(inventoryRef, {
    ownedItemIds: ["banner_elite", "banner_genius", "banner_hero", "banner_legend"],
    equippedBannerId: "banner_legend",
    updatedAt: t,
  });
  await assertSucceeds(buyLegend.commit());

  // 9. ALLOW unequipping owned banner
  await assertSucceeds(
    inventoryRef.update({
      equippedBannerId: null,
      updatedAt: t,
    })
  );

  const endWallet = await assertSucceeds(walletRef.get());
  assert.equal(endWallet.data().balance, 4600);
  assert.equal(endWallet.data().lifetimeEarned, 10000);
  assert.equal(endWallet.data().lifetimeSpent, 5400);
});

test("Profile customization: countryCode, coverId, username_reservations, and 125-coin name change rules", async () => {
  const UID_A = "custom_alice";
  const UID_B = "custom_bob";
  const aliceDb = testEnv.authenticatedContext(UID_A, { email: "custom_alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(UID_B, { email: "custom_bob@example.com", email_verified: true }).firestore();
  const t = new Date(Date.now() - 2000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(UID_A).collection("coin_wallet").doc("current").set({
      userId: UID_A,
      balance: 300,
      lifetimeEarned: 300,
      lifetimeSpent: 0,
      createdAt: t,
      updatedAt: t,
    });
  });

  // 1. Valid profile create with countryCode, coverId, profileSetupCompleted
  const aliceUserRef = aliceDb.collection("users").doc(UID_A);
  await assertSucceeds(
    aliceUserRef.set({
      userId: UID_A,
      displayName: "AliceOne",
      countryCode: "EG",
      coverId: "cover_aurora_peaks",
      profileSetupCompleted: true,
      highestRoundScore: 0,
      totalScore: 0,
      xp: 0,
      level: 1,
      completedRounds: 0,
      currentRoundNumber: 1,
      totalCorrect: 0,
      totalWrong: 0,
      bestStreak: 0,
      createdAt: t,
      updatedAt: t,
    })
  );

  // 2. Invalid countryCode format rejected
  await assertFails(aliceUserRef.update({ countryCode: "egypt", updatedAt: t }));

  // 3. Leaderboard entry with countryCode allowed
  await assertSucceeds(
    aliceDb.collection("leaderboard_periods").doc("all_time").collection("entries").doc(UID_A).set({
      userId: UID_A,
      periodId: "all_time",
      displayName: "AliceOne",
      countryCode: "EG",
      score: 100,
      xp: 50,
      level: 1,
      completedRounds: 1,
      bestStreak: 2,
      badgeIds: [],
      createdAt: t,
      updatedAt: t,
    })
  );

  // 4. Username reservation: Alice reserves key; Bob cannot hijack or delete it
  const keyOld = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
  const keyNew = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
  await assertSucceeds(
    aliceDb.collection("username_reservations").doc(keyOld).set({
      userId: UID_A,
      displayName: "AliceOne",
      nameKey: keyOld,
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertFails(
    bobDb.collection("username_reservations").doc(keyOld).set({
      userId: UID_B,
      displayName: "FakeAlice",
      nameKey: keyOld,
      createdAt: t,
      updatedAt: t,
    })
  );
  await assertFails(bobDb.collection("username_reservations").doc(keyOld).delete());

  // 5. Underpaying for name change (100 instead of 125) MUST FAIL
  const walletRef = aliceUserRef.collection("coin_wallet").doc("current");
  const badBatch = aliceDb.batch();
  badBatch.set(aliceUserRef.collection("name_changes").doc("name_bad_1"), {
    userId: UID_A,
    changeId: "name_bad_1",
    oldName: "AliceOne",
    newName: "AlicePro",
    nameKey: keyNew,
    pricePaid: 100,
    changedAt: t,
  });
  badBatch.update(walletRef, {
    balance: 200,
    lifetimeSpent: 100,
    lastNameChangeId: "name_bad_1",
    updatedAt: t,
  });
  await assertFails(badBatch.commit());

  // 6. Valid atomic paid name change (exactly 125 coins) succeeds & updates reservation + profile
  const goodBatch = aliceDb.batch();
  goodBatch.set(aliceUserRef.collection("name_changes").doc("name_ok_1"), {
    userId: UID_A,
    changeId: "name_ok_1",
    oldName: "AliceOne",
    newName: "AlicePro",
    nameKey: keyNew,
    pricePaid: 125,
    changedAt: t,
  });
  goodBatch.update(walletRef, {
    balance: 175,
    lifetimeSpent: 125,
    lastNameChangeId: "name_ok_1",
    updatedAt: t,
  });
  goodBatch.set(aliceDb.collection("username_reservations").doc(keyNew), {
    userId: UID_A,
    displayName: "AlicePro",
    nameKey: keyNew,
    createdAt: t,
    updatedAt: t,
  });
  goodBatch.delete(aliceDb.collection("username_reservations").doc(keyOld));
  goodBatch.update(aliceUserRef, { displayName: "AlicePro", updatedAt: t });
  await assertSucceeds(goodBatch.commit());

  const walletAfter = await assertSucceeds(walletRef.get());
  assert.equal(walletAfter.data().balance, 175);
  assert.equal(walletAfter.data().lifetimeSpent, 125);

  // 7. Name change receipt is write-once (update/delete denied)
  await assertFails(
    aliceUserRef.collection("name_changes").doc("name_ok_1").update({ pricePaid: 0 })
  );
  await assertFails(aliceUserRef.collection("name_changes").doc("name_ok_1").delete());
});

test("12. Milestone achievement claims enforce thresholds, exact rewards, and prevent duplicates", async () => {
  const UID_A = "ach_alice";
  const UID_B = "ach_bob";
  const t = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(UID_A).set({
      userId: UID_A,
      displayName: "AchieverA",
      highestRoundScore: 1000,
      totalScore: 5000,
      completedRounds: 10,
      currentRoundNumber: 11,
      totalCorrect: 120,
      totalWrong: 5,
      bestStreak: 8,
      createdAt: t,
      updatedAt: t,
    });
    await db.collection("users").doc(UID_A).collection("coin_wallet").doc("current").set({
      userId: UID_A,
      balance: 20,
      lifetimeEarned: 20,
      lifetimeSpent: 0,
      createdAt: t,
      updatedAt: t,
    });
    await db.collection("users").doc(UID_B).set({
      userId: UID_B,
      displayName: "NewbieB",
      highestRoundScore: 500,
      totalScore: 500,
      completedRounds: 50,
      currentRoundNumber: 51,
      totalCorrect: 550,
      totalWrong: 20,
      bestStreak: 10,
      createdAt: t,
      updatedAt: t,
    });
  });

  const aliceDb = testEnv.authenticatedContext(UID_A).firestore();
  const bobDb = testEnv.authenticatedContext(UID_B).firestore();
  const aliceUserRef = aliceDb.collection("users").doc(UID_A);
  const aliceWalletRef = aliceUserRef.collection("coin_wallet").doc("current");

  // 1. Locked achievement (500 required, only 120 correct) MUST FAIL
  const lockedBatch = aliceDb.batch();
  lockedBatch.set(aliceUserRef.collection("achievement_claims").doc("ach_correct_500"), {
    userId: UID_A,
    achievementId: "ach_correct_500",
    requiredCorrect: 500,
    coinsAwarded: 150,
    claimedAt: t,
  });
  lockedBatch.update(aliceWalletRef, {
    balance: 170,
    lifetimeEarned: 170,
    lastAchievementId: "ach_correct_500",
    updatedAt: t,
  });
  await assertFails(lockedBatch.commit());

  // 2. Spoofed reward amount (500 instead of 50) MUST FAIL
  const spoofBatch = aliceDb.batch();
  spoofBatch.set(aliceUserRef.collection("achievement_claims").doc("ach_correct_100"), {
    userId: UID_A,
    achievementId: "ach_correct_100",
    requiredCorrect: 100,
    coinsAwarded: 500,
    claimedAt: t,
  });
  spoofBatch.update(aliceWalletRef, {
    balance: 520,
    lifetimeEarned: 520,
    lastAchievementId: "ach_correct_100",
    updatedAt: t,
  });
  await assertFails(spoofBatch.commit());

  // 3. Valid atomic claim for ach_correct_100 (+50 coins) SUCCEEDS
  const okBatch = aliceDb.batch();
  okBatch.set(aliceUserRef.collection("achievement_claims").doc("ach_correct_100"), {
    userId: UID_A,
    achievementId: "ach_correct_100",
    requiredCorrect: 100,
    coinsAwarded: 50,
    claimedAt: t,
  });
  okBatch.update(aliceWalletRef, {
    balance: 70,
    lifetimeEarned: 70,
    lastAchievementId: "ach_correct_100",
    updatedAt: t,
  });
  await assertSucceeds(okBatch.commit());

  // 4. Duplicate claim MUST FAIL
  const dupBatch = aliceDb.batch();
  dupBatch.set(aliceUserRef.collection("achievement_claims").doc("ach_correct_100"), {
    userId: UID_A,
    achievementId: "ach_correct_100",
    requiredCorrect: 100,
    coinsAwarded: 50,
    claimedAt: t,
  });
  dupBatch.update(aliceWalletRef, {
    balance: 120,
    lifetimeEarned: 120,
    lastAchievementId: "ach_correct_100",
    updatedAt: t,
  });
  await assertFails(dupBatch.commit());

  // 5. Update/delete receipt MUST FAIL
  await assertFails(
    aliceUserRef.collection("achievement_claims").doc("ach_correct_100").update({ coinsAwarded: 999 })
  );
  await assertFails(
    aliceUserRef.collection("achievement_claims").doc("ach_correct_100").delete()
  );

  // 6. Cross-user read MUST FAIL
  await assertFails(
    bobDb.collection("users").doc(UID_A).collection("achievement_claims").doc("ach_correct_100").get()
  );

  // 7. Create-wallet achievement claim for Bob (550 correct >= 500 -> +150 coins) SUCCEEDS
  const bobUserRef = bobDb.collection("users").doc(UID_B);
  const bobCreateBatch = bobDb.batch();
  bobCreateBatch.set(bobUserRef.collection("achievement_claims").doc("ach_correct_500"), {
    userId: UID_B,
    achievementId: "ach_correct_500",
    requiredCorrect: 500,
    coinsAwarded: 150,
    claimedAt: t,
  });
  bobCreateBatch.set(bobUserRef.collection("coin_wallet").doc("current"), {
    userId: UID_B,
    balance: 150,
    lifetimeEarned: 150,
    lifetimeSpent: 0,
    lastAchievementId: "ach_correct_500",
    createdAt: t,
    updatedAt: t,
  });
  await assertSucceeds(bobCreateBatch.commit());
});

test("Daily and weekly missions enforce monotonic progress, verified completion, period matching, and write-once coin rewards", async () => {
  const UID_A = "alice_missions";
  const UID_B = "bob_missions";
  const t = new Date(Date.now() - 2000);
  const dailyPeriod = "daily_2026-12-21";
  const weeklyPeriod = "weekly_2026_W52";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(UID_A).collection("coin_wallet").doc("current").set({
      userId: UID_A,
      balance: 20,
      lifetimeEarned: 20,
      lifetimeSpent: 0,
      createdAt: t,
      updatedAt: t,
    });
  });

  const aliceDb = testEnv.authenticatedContext(UID_A).firestore();
  const bobDb = testEnv.authenticatedContext(UID_B).firestore();
  const aliceUserRef = aliceDb.collection("users").doc(UID_A);
  const aliceWalletRef = aliceUserRef.collection("coin_wallet").doc("current");
  const aliceDailyProgRef = aliceUserRef.collection("mission_progress").doc(dailyPeriod);

  // 1. Owner creates daily mission progress (5/20 correct, 1 category)
  await assertSucceeds(
    aliceDailyProgRef.set({
      userId: UID_A,
      periodId: dailyPeriod,
      correctAnswers: 5,
      completedRounds: 0,
      bestStreak: 3,
      dailyChallengesCompleted: 0,
      answeredCategories: ["SCIENCE"],
      createdAt: t,
      updatedAt: t,
    })
  );

  // 2. Decreasing progress MUST fail; cross-user read/write & delete MUST fail
  await assertFails(
    aliceDailyProgRef.update({ correctAnswers: 4, updatedAt: t })
  );
  await assertFails(
    bobDb.collection("users").doc(UID_A).collection("mission_progress").doc(dailyPeriod).get()
  );
  await assertFails(aliceDailyProgRef.delete());

  // 3. Claiming unfinished daily_correct_20 (5 < 20) MUST fail
  const unfinishedClaimId = `${dailyPeriod}__daily_correct_20`;
  const unfinishedBatch = aliceDb.batch();
  unfinishedBatch.set(aliceUserRef.collection("mission_claims").doc(unfinishedClaimId), {
    userId: UID_A,
    claimId: unfinishedClaimId,
    periodId: dailyPeriod,
    missionId: "daily_correct_20",
    coinsAwarded: 15,
    claimedAt: t,
  });
  unfinishedBatch.update(aliceWalletRef, {
    balance: 35,
    lifetimeEarned: 35,
    lastMissionClaimId: unfinishedClaimId,
    updatedAt: t,
  });
  await assertFails(unfinishedBatch.commit());

  // 4. Advance daily progress to 20 correct, 2 rounds, 3 categories
  await assertSucceeds(
    aliceDailyProgRef.update({
      correctAnswers: 20,
      completedRounds: 2,
      bestStreak: 10,
      dailyChallengesCompleted: 1,
      answeredCategories: ["SCIENCE", "HISTORY", "GEOGRAPHY"],
      updatedAt: t,
    })
  );

  // 5. Spoofed reward amount (50 instead of 15) MUST fail
  const spoofBatch = aliceDb.batch();
  spoofBatch.set(aliceUserRef.collection("mission_claims").doc(unfinishedClaimId), {
    userId: UID_A,
    claimId: unfinishedClaimId,
    periodId: dailyPeriod,
    missionId: "daily_correct_20",
    coinsAwarded: 50,
    claimedAt: t,
  });
  spoofBatch.update(aliceWalletRef, {
    balance: 70,
    lifetimeEarned: 70,
    lastMissionClaimId: unfinishedClaimId,
    updatedAt: t,
  });
  await assertFails(spoofBatch.commit());

  // 6. Period mismatch (weekly mission claimed under daily period) MUST fail
  const mismatchId = `${dailyPeriod}__weekly_correct_100`;
  const mismatchBatch = aliceDb.batch();
  mismatchBatch.set(aliceUserRef.collection("mission_claims").doc(mismatchId), {
    userId: UID_A,
    claimId: mismatchId,
    periodId: dailyPeriod,
    missionId: "weekly_correct_100",
    coinsAwarded: 75,
    claimedAt: t,
  });
  mismatchBatch.update(aliceWalletRef, {
    balance: 95,
    lifetimeEarned: 95,
    lastMissionClaimId: mismatchId,
    updatedAt: t,
  });
  await assertFails(mismatchBatch.commit());

  // 7. Valid atomic daily mission claim (+15 coins -> 35) SUCCEEDS
  const okBatch = aliceDb.batch();
  okBatch.set(aliceUserRef.collection("mission_claims").doc(unfinishedClaimId), {
    userId: UID_A,
    claimId: unfinishedClaimId,
    periodId: dailyPeriod,
    missionId: "daily_correct_20",
    coinsAwarded: 15,
    claimedAt: t,
  });
  okBatch.update(aliceWalletRef, {
    balance: 35,
    lifetimeEarned: 35,
    lastMissionClaimId: unfinishedClaimId,
    updatedAt: t,
  });
  await assertSucceeds(okBatch.commit());

  // 8. Duplicate claim, receipt edit/delete, and cross-user read MUST fail
  const dupBatch = aliceDb.batch();
  dupBatch.set(aliceUserRef.collection("mission_claims").doc(unfinishedClaimId), {
    userId: UID_A,
    claimId: unfinishedClaimId,
    periodId: dailyPeriod,
    missionId: "daily_correct_20",
    coinsAwarded: 15,
    claimedAt: t,
  });
  dupBatch.update(aliceWalletRef, {
    balance: 50,
    lifetimeEarned: 50,
    lastMissionClaimId: unfinishedClaimId,
    updatedAt: t,
  });
  await assertFails(dupBatch.commit());
  await assertFails(aliceUserRef.collection("mission_claims").doc(unfinishedClaimId).update({ coinsAwarded: 99 }));
  await assertFails(aliceUserRef.collection("mission_claims").doc(unfinishedClaimId).delete());
  await assertFails(bobDb.collection("users").doc(UID_A).collection("mission_claims").doc(unfinishedClaimId).get());

  // 9. Valid weekly mission claim creating wallet for Bob (+75 coins) SUCCEEDS
  const bobUserRef = bobDb.collection("users").doc(UID_B);
  const bobWeeklyProgRef = bobUserRef.collection("mission_progress").doc(weeklyPeriod);
  await assertSucceeds(
    bobWeeklyProgRef.set({
      userId: UID_B,
      periodId: weeklyPeriod,
      correctAnswers: 100,
      completedRounds: 10,
      bestStreak: 10,
      dailyChallengesCompleted: 3,
      answeredCategories: ["SCIENCE", "HISTORY", "GEOGRAPHY", "LITERATURE", "SPORTS"],
      createdAt: t,
      updatedAt: t,
    })
  );
  const weeklyClaimId = `${weeklyPeriod}__weekly_correct_100`;
  const bobBatch = bobDb.batch();
  bobBatch.set(bobUserRef.collection("mission_claims").doc(weeklyClaimId), {
    userId: UID_B,
    claimId: weeklyClaimId,
    periodId: weeklyPeriod,
    missionId: "weekly_correct_100",
    coinsAwarded: 75,
    claimedAt: t,
  });
  bobBatch.set(bobUserRef.collection("coin_wallet").doc("current"), {
    userId: UID_B,
    balance: 75,
    lifetimeEarned: 75,
    lifetimeSpent: 0,
    lastMissionClaimId: weeklyClaimId,
    createdAt: t,
    updatedAt: t,
  });
  await assertSucceeds(bobBatch.commit());
});

test("Player statistics document enforces owner-only access, allowed categories, monotonic counters, and no delete", async () => {
  const UID_A = "alice_stats";
  const UID_B = "bob_stats";
  const t = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(UID_A).firestore();
  const bobDb = testEnv.authenticatedContext(UID_B).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const aliceStatsRef = aliceDb.collection("users").doc(UID_A).collection("statistics").doc("current");

  // Unauthenticated and cross-user denied
  await assertFails(unauthDb.collection("users").doc(UID_A).collection("statistics").doc("current").get());
  await assertFails(bobDb.collection("users").doc(UID_A).collection("statistics").doc("current").get());
  await assertFails(aliceDb.collection("users").doc(UID_A).collection("statistics").get());

  // Wrong docId rejected
  await assertFails(
    aliceDb.collection("users").doc(UID_A).collection("statistics").doc("other").set({
      userId: UID_A,
      totalPlayTimeMs: 1000,
      liveCorrectCount: 1,
      liveWrongCount: 0,
      categoryStats: { SCIENCE: { correct: 1, wrong: 0 } },
      createdAt: t,
      updatedAt: t,
    })
  );

  // Invalid category key rejected
  await assertFails(
    aliceStatsRef.set({
      userId: UID_A,
      totalPlayTimeMs: 1000,
      liveCorrectCount: 1,
      liveWrongCount: 0,
      categoryStats: { INVALID_CAT: { correct: 1, wrong: 0 } },
      createdAt: t,
      updatedAt: t,
    })
  );

  // Valid create succeeds
  await assertSucceeds(
    aliceStatsRef.set({
      userId: UID_A,
      totalPlayTimeMs: 25000,
      liveCorrectCount: 5,
      liveWrongCount: 2,
      categoryStats: {
        SCIENCE: { correct: 3, wrong: 1 },
        LOGIC: { correct: 2, wrong: 1 },
      },
      createdAt: t,
      updatedAt: t,
    })
  );

  // Valid monotonic update succeeds (including OBSERVATION & TRICKY)
  await assertSucceeds(
    aliceStatsRef.update({
      totalPlayTimeMs: 60000,
      liveCorrectCount: 8,
      liveWrongCount: 3,
      categoryStats: {
        SCIENCE: { correct: 4, wrong: 1 },
        LOGIC: { correct: 2, wrong: 1 },
        OBSERVATION: { correct: 1, wrong: 1 },
        TRICKY: { correct: 1, wrong: 0 },
      },
      updatedAt: t,
    })
  );

  // Decreasing counters rejected
  await assertFails(
    aliceStatsRef.update({
      totalPlayTimeMs: 10000,
      updatedAt: t,
    })
  );
  await assertFails(
    aliceStatsRef.update({
      liveCorrectCount: 7,
      updatedAt: t,
    })
  );
  await assertFails(
    aliceStatsRef.update({
      liveWrongCount: 1,
      updatedAt: t,
    })
  );

  // Cross-user write and delete rejected
  await assertFails(
    bobDb.collection("users").doc(UID_A).collection("statistics").doc("current").update({
      liveCorrectCount: 99,
      updatedAt: t,
    })
  );
  await assertFails(aliceStatsRef.delete());
});
